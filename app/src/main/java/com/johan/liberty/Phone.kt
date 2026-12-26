package com.johan.liberty

import android.Manifest
import android.app.ActivityManager
import android.app.Activity
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import java.io.File
import java.util.Locale

// ---------- chhote helpers (Commands.kt bhi inka istemal karta hai) ----------

internal fun anyOf(text: String, vararg words: String): Boolean = words.any { text.contains(it) }

internal fun hasWord(text: String, vararg words: String): Boolean =
    words.any { Regex("\\b" + Regex.escape(it) + "\\b").containsMatchIn(text) }

internal fun stripWords(input: String, words: List<String>): String {
    var s = input
    for (w in words) {
        s = s.replace(Regex("\\b" + Regex.escape(w) + "\\b"), " ")
    }
    return s.trim().replace(Regex("\\s+"), " ")
}

private fun firstNumber(text: String): Int? =
    Regex("(\\d{1,3})").find(text)?.value?.toIntOrNull()

private fun newTask(i: Intent): Intent = i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

// ---------- contacts ----------

internal fun isNumber(who: String): Boolean {
    val digits = who.replace(Regex("[^0-9]"), "")
    return who.matches(Regex("[0-9 +\\-]+")) && digits.length >= 8
}

internal fun normalize(raw: String): String {
    var d = raw.replace(Regex("[^0-9]"), "")
    if (d.startsWith("0")) d = d.drop(1)
    if (d.length == 10) d = "91$d"
    return d
}

internal fun hasContacts(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

internal fun askContacts(context: Context) {
    (context as? Activity)?.requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 77)
}

// naam aur normalized number lautata hai
internal fun contactLookup(context: Context, name: String): Pair<String, String>? {
    val cursor = context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        ),
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
        arrayOf("%$name%"),
        null
    ) ?: return null
    cursor.use {
        if (it.moveToFirst()) {
            val n = it.getString(1) ?: return null
            return Pair(it.getString(0) ?: name, normalize(n))
        }
    }
    return null
}

// ---------- settings shortcuts ----------

private class Shortcut(
    val keys: List<String>,
    val action: String,
    val label: String,
    val toggle: Boolean
)

private val shortcuts = listOf(
    Shortcut(
        listOf("notification access", "notification permission"),
        Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, "Notification access", false
    ),
    Shortcut(
        listOf("battery saver", "power saving", "power saver"),
        Settings.ACTION_BATTERY_SAVER_SETTINGS, "Battery saver", true
    ),
    Shortcut(
        listOf("mobile data", "mobile network"),
        Settings.ACTION_WIRELESS_SETTINGS, "Mobile network", true
    ),
    Shortcut(
        listOf("airplane", "aeroplane", "flight mode"),
        Settings.ACTION_AIRPLANE_MODE_SETTINGS, "Airplane mode", true
    ),
    Shortcut(
        listOf("bluetooth", "blue tooth", "ब्लूटूथ"),
        Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth", true
    ),
    Shortcut(
        listOf("wifi", "wi fi", "wai fai", "वाईफाई", "वाई फाई"),
        Settings.ACTION_WIFI_SETTINGS, "Wi-Fi", true
    ),
    Shortcut(
        listOf("location", "gps"),
        Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location", true
    ),
    Shortcut(listOf("storage"), Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "Storage", false),
    Shortcut(listOf("display", "screen timeout"), Settings.ACTION_DISPLAY_SETTINGS, "Display", false),
    Shortcut(listOf("sound", "ringtone"), Settings.ACTION_SOUND_SETTINGS, "Sound", false),
    Shortcut(listOf("accessibility"), Settings.ACTION_ACCESSIBILITY_SETTINGS, "Accessibility", false),
    Shortcut(listOf("security"), Settings.ACTION_SECURITY_SETTINGS, "Security", false),
    Shortcut(listOf("date and time", "date time"), Settings.ACTION_DATE_SETTINGS, "Date aur time", false),
    Shortcut(listOf("all apps", "app settings", "apps settings"), Settings.ACTION_APPLICATION_SETTINGS, "Apps", false),
    Shortcut(listOf("settings", "setting", "सेटिंग"), Settings.ACTION_SETTINGS, "Settings", false)
)

private fun matchShortcut(text: String): Shortcut? {
    val opens = hasWord(text, "open", "launch", "kholo", "khol", "on", "off", "band", "chalu", "enable", "disable", "dikhao")
    val settingsWord = hasWord(text, "settings", "setting") || text.contains("सेटिंग")
    val s = shortcuts.firstOrNull { sc -> sc.keys.any { text.contains(it) } } ?: return null
    val ok = when {
        s.keys.contains("notification access") -> true
        s.toggle -> opens || settingsWord
        else -> settingsWord
    }
    return if (ok) s else null
}

fun hasSettingsShortcut(text: String): Boolean = matchShortcut(text) != null

fun openSettingsShortcut(context: Context, text: String): String {
    val s = matchShortcut(text) ?: return "Ye settings screen mujhe samajh nahi aayi."
    val toggling = hasWord(text, "on", "off", "band", "chalu", "enable", "disable")
    return try {
        context.startActivity(newTask(Intent(s.action)))
        val extra = if (s.toggle && toggling) {
            " Android third-party app ko ise seedha on ya off karne nahi deta, isliye switch aap khud dabao."
        } else {
            ""
        }
        "${s.label} settings khol raha hoon.$extra"
    } catch (e: Exception) {
        "Ye settings screen is phone par nahi mili."
    }
}

// ---------- volume ----------

fun isVolumeText(text: String): Boolean =
    hasWord(text, "volume", "awaaz", "sound", "ringer", "silent", "vibrate", "vibration", "mute", "ringtone") ||
        text.contains("आवाज")

fun volumeControl(context: Context, text: String): String {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    if (hasWord(text, "silent", "vibrate", "vibration", "ringer") || anyOf(text, "normal mode", "ring mode")) {
        return ringerMode(context, am, text)
    }
    val stream = when {
        hasWord(text, "ring", "ringtone") -> AudioManager.STREAM_RING
        hasWord(text, "alarm") -> AudioManager.STREAM_ALARM
        hasWord(text, "notification") -> AudioManager.STREAM_NOTIFICATION
        else -> AudioManager.STREAM_MUSIC
    }
    val name = when (stream) {
        AudioManager.STREAM_RING -> "Ringtone"
        AudioManager.STREAM_ALARM -> "Alarm"
        AudioManager.STREAM_NOTIFICATION -> "Notification"
        else -> "Music"
    }
    val max = am.getStreamMaxVolume(stream)
    val number = firstNumber(text)
    return try {
        when {
            hasWord(text, "mute", "band", "zero", "chup") -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                "$name volume mute kar diya."
            }
            hasWord(text, "max", "maximum", "full", "poori") -> {
                am.setStreamVolume(stream, max, AudioManager.FLAG_SHOW_UI)
                "$name volume sabse zyada kar diya."
            }
            number != null -> {
                val pct = number.coerceIn(0, 100)
                am.setStreamVolume(stream, (pct * max + 50) / 100, AudioManager.FLAG_SHOW_UI)
                "$name volume $pct percent kar diya."
            }
            hasWord(text, "up", "badhao", "badha", "zyada", "increase", "louder", "tez") -> {
                repeat(2) {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                }
                "$name volume badha diya."
            }
            hasWord(text, "down", "kam", "ghatao", "decrease", "quieter", "dheema", "halka") -> {
                repeat(2) {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                }
                "$name volume kam kar diya."
            }
            else -> "Volume kitna? Jaise: volume 50 percent, volume badhao, mute."
        }
    } catch (e: SecurityException) {
        "Android is volume ko badalne nahi de raha (Do Not Disturb ki rok ho sakti hai)."
    }
}

private fun ringerMode(context: Context, am: AudioManager, text: String): String {
    val want = when {
        hasWord(text, "silent") -> AudioManager.RINGER_MODE_SILENT
        hasWord(text, "vibrate", "vibration") -> AudioManager.RINGER_MODE_VIBRATE
        else -> AudioManager.RINGER_MODE_NORMAL
    }
    return try {
        am.ringerMode = want
        if (am.ringerMode != want) {
            "Android ne mode nahi badla. Shayad Do Not Disturb access chahiye."
        } else {
            when (want) {
                AudioManager.RINGER_MODE_SILENT -> "Silent mode laga diya."
                AudioManager.RINGER_MODE_VIBRATE -> "Vibrate mode laga diya."
                else -> "Normal ring mode laga diya."
            }
        }
    } catch (e: SecurityException) {
        try {
            context.startActivity(newTask(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)))
        } catch (e2: Exception) {
            // settings nahi khuli
        }
        "Is mode ke liye Do Not Disturb access chahiye. Settings khol di hai, Johan Liberty ko allow karo, phir dobara bolo."
    }
}

// ---------- brightness ----------

fun brightnessControl(context: Context, text: String): String {
    if (!Settings.System.canWrite(context)) {
        return try {
            val i = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:" + context.packageName)
            )
            context.startActivity(newTask(i))
            "Brightness badalne ke liye ek baar Modify system settings ki ijazat deni hogi. Settings khol di hai, Johan Liberty ko allow karo, phir dobara bolo."
        } catch (e: Exception) {
            "Brightness ki ijazat wali screen nahi khul paayi."
        }
    }
    val resolver = context.contentResolver
    val cur = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    val number = firstNumber(text)
    val target = when {
        hasWord(text, "max", "maximum", "full", "poori") -> 255
        hasWord(text, "min", "minimum", "lowest") -> 10
        number != null -> (number.coerceIn(1, 100) * 255 / 100)
        hasWord(text, "up", "badhao", "badha", "increase", "zyada", "tez") -> (cur + 51).coerceAtMost(255)
        hasWord(text, "down", "kam", "decrease", "dheema", "ghatao") -> (cur - 51).coerceAtLeast(10)
        else -> return "Brightness kitni? Jaise: brightness 50 percent, brightness badhao, brightness kam."
    }
    return try {
        Settings.System.putInt(
            resolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, target)
        "Brightness ${target * 100 / 255} percent kar di. Auto brightness band ho gayi hai."
    } catch (e: Exception) {
        "Brightness badal nahi paayi: ${e.message}"
    }
}

// ---------- torch ----------

private object TorchState {
    var on = false
}

fun torchControl(context: Context, text: String): String {
    val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val id = try {
        cm.cameraIdList.firstOrNull { cid ->
            val c = cm.getCameraCharacteristics(cid)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (e: Exception) {
        null
    }
    if (id == null) return "Is phone mein torch nahi mili."
    val wantOn = when {
        hasWord(text, "off", "band", "bandh", "bujha", "bujhao") || text.contains("बंद") -> false
        hasWord(text, "on", "chalu", "jala", "jalao", "start") -> true
        else -> !TorchState.on
    }
    return try {
        cm.setTorchMode(id, wantOn)
        TorchState.on = wantOn
        if (wantOn) "Torch chalu kar di." else "Torch band kar di."
    } catch (e: Exception) {
        "Torch nahi chal paayi: ${e.message}"
    }
}

// ---------- battery, storage, RAM ----------

private fun gb(bytes: Long): String = String.format(Locale.US, "%.1f GB", bytes / 1073741824.0)

fun batteryInfo(context: Context): String {
    val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?: return "Battery ki jaankari nahi mili."
    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
    val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0
    val state = if (charging) "charge ho rahi hai" else "charge nahi ho rahi"
    return "Battery $pct percent hai, $state. Temperature " +
        String.format(Locale.US, "%.1f", temp) + " degree."
}

fun storageInfo(): String {
    val st = StatFs(Environment.getDataDirectory().path)
    return "Storage: ${gb(st.totalBytes)} mein se ${gb(st.availableBytes)} khaali hai."
}

fun ramInfo(context: Context): String {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    return "RAM: ${gb(mi.totalMem)} mein se ${gb(mi.availMem)} khaali hai."
}

fun isBatteryQuery(text: String): Boolean =
    hasWord(text, "battery", "charge", "charging") || text.contains("बैटरी")

fun isStorageQuery(text: String): Boolean =
    hasWord(text, "storage", "space", "jagah", "memory") &&
        anyOf(text, "kitn", "how much", "free", "khaali", "khali", "bacha", "bachi", "check", "status", "info", "left", "batao")

fun isRamQuery(text: String): Boolean = hasWord(text, "ram")

// ---------- file search ----------

fun hasFileSearch(text: String): Boolean =
    hasWord(text, "find", "search", "dhoondo", "dhundo", "khojo", "dhoondh", "dhundh") &&
        hasWord(text, "file", "files", "document", "documents", "pdf", "photo", "photos", "video", "videos")

private fun mediaPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private fun hasMedia(context: Context): Boolean =
    mediaPermissions().any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

fun allFilesAccess(context: Context): String {
    if (Build.VERSION.SDK_INT < 30) {
        return "Is Android version par alag all files access ki zaroorat nahi, storage permission kaafi hai."
    }
    if (Environment.isExternalStorageManager()) return "All files access pehle se allow hai."
    return try {
        val i = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:" + context.packageName)
        )
        context.startActivity(newTask(i))
        "All files access ki screen khol di hai. Ye badi ijazat hai, sirf tabhi do jab documents bhi dhoondhne hon. Johan files na badalta hai, na bhejta hai."
    } catch (e: Exception) {
        "All files access ki screen nahi khul paayi."
    }
}

private fun mediaSearch(context: Context, q: String): List<String> {
    val uri = MediaStore.Files.getContentUri("external")
    val projection = if (Build.VERSION.SDK_INT >= 29) {
        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH)
    } else {
        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATA)
    }
    val out = mutableListOf<String>()
    context.contentResolver.query(
        uri,
        projection,
        MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?",
        arrayOf("%$q%"),
        MediaStore.MediaColumns.DATE_MODIFIED + " DESC"
    )?.use { c ->
        while (c.moveToNext() && out.size < 10) {
            val name = c.getString(0) ?: continue
            val folder = c.getString(1) ?: ""
            out.add(if (folder.isEmpty()) name else "$name ($folder)")
        }
    }
    return out
}

private fun walkSearch(q: String): List<String> {
    val root = Environment.getExternalStorageDirectory()
    val out = mutableListOf<String>()
    val deadline = System.currentTimeMillis() + 2500
    val queue = ArrayDeque<Pair<File, Int>>()
    queue.add(Pair(root, 0))
    while (queue.isNotEmpty() && out.size < 10 && System.currentTimeMillis() < deadline) {
        val (dir, depth) = queue.removeFirst()
        val kids = dir.listFiles() ?: continue
        for (k in kids) {
            if (k.name.startsWith(".")) continue
            if (k.isDirectory) {
                if (depth < 6 && k.name != "Android") queue.add(Pair(k, depth + 1))
            } else if (k.name.contains(q, ignoreCase = true)) {
                out.add("${k.name} (${k.parentFile?.name ?: ""})")
                if (out.size >= 10) break
            }
        }
    }
    return out
}

fun fileSearch(context: Context, text: String): String {
    val q = stripWords(
        text,
        listOf(
            "find", "search", "dhoondo", "dhundo", "khojo", "dhoondh", "dhundh",
            "file", "files", "document", "documents", "photo", "photos", "video", "videos",
            "mera", "meri", "mere", "naam", "name", "named", "wali", "wala", "wale",
            "ka", "ki", "ke", "my", "the", "a", "johan", "please", "karo", "do"
        )
    )
    if (q.isEmpty()) return "Kaunsi file? Jaise: find file resume."
    val results: List<String>
    val limit: String
    if (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) {
        results = walkSearch(q)
        limit = ""
    } else {
        if (!hasMedia(context)) {
            (context as? Activity)?.requestPermissions(mediaPermissions(), 78)
            return "File search ke liye storage ki ijazat chahiye. Popup aaye to Allow karo, phir dobara bolo."
        }
        results = mediaSearch(context, q)
        limit = " Main abhi sirf photos, videos aur music dhoondh sakta hoon. Documents ke liye all files access do bolo."
    }
    if (results.isEmpty()) return "$q naam ki koi file nahi mili.$limit"
    val shown = results.take(5).mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("  ")
    return "${results.size} file mili: $shown.$limit"
}

// ---------- notifications ----------

private fun notifAccessEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        ?: return false
    return flat.contains(context.packageName)
}

fun openNotifAccess(context: Context): String {
    return try {
        context.startActivity(newTask(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
        "Notification access ki screen khol di hai. Wahan Johan Liberty ko on karo. Agar switch grey ho, to App info mein teen dots dabakar Allow restricted settings chuno."
    } catch (e: Exception) {
        "Notification access ki screen nahi khul paayi."
    }
}

private fun appLabel(context: Context, pkg: String): String {
    return try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg.substringAfterLast('.')
    }
}

fun readNotifications(context: Context): String {
    if (!notifAccessEnabled(context)) return openNotifAccess(context)
    val svc = JohanNotifService.instance
        ?: return "Notification access on hai, par service abhi jagi nahi. Kuch der baad dobara bolo."
    val all = try {
        svc.activeNotifications?.toList() ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }
    val items = all
        .filter {
            !it.isOngoing &&
                it.packageName != context.packageName &&
                (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
        }
        .sortedByDescending { it.postTime }
        .take(5)
    if (items.isEmpty()) return "Abhi koi naya notification nahi hai."
    val parts = items.mapIndexed { i, n ->
        val ex = n.notification.extras
        val title = ex?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val body = ex?.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val joined = (title + " " + body).lowercase(Locale.ROOT)
        val secret = Regex("\\b\\d{4,8}\\b").containsMatchIn(joined) ||
            anyOf(joined, "otp", "verification code", "one time password")
        val shownBody = if (secret) "Code wala message hai, text nahi padhunga." else body.take(120)
        "${i + 1}. ${appLabel(context, n.packageName)}: $title. $shownBody"
    }
    return "Aapke ${items.size} notifications. " + parts.joinToString(" ")
}

// ---------- alarms, timers, reminders ----------

private fun fmtClock(h: Int, m: Int): String {
    val h12 = if (h % 12 == 0) 12 else h % 12
    val suffix = if (h < 12) "AM" else "PM"
    return String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
}

private fun parseClock(text: String): Pair<Int, Int>? {
    val colon = Regex("(\\d{1,2})\\s*[:.]\\s*(\\d{2})").find(text)
    val spaced = Regex("\\b(\\d{1,2})\\s+(\\d{2})\\b").find(text)
    val simple = Regex("\\b(\\d{1,2})\\s*(?:baje|bje|o clock|oclock|am|pm|a m|p m)").find(text)
    val bare = Regex("\\b(\\d{1,2})\\b").find(text)
    val parsed: Pair<Int, Int> = when {
        colon != null -> Pair(colon.groupValues[1].toInt(), colon.groupValues[2].toInt())
        spaced != null -> Pair(spaced.groupValues[1].toInt(), spaced.groupValues[2].toInt())
        simple != null -> Pair(simple.groupValues[1].toInt(), 0)
        bare != null -> Pair(bare.groupValues[1].toInt(), 0)
        else -> return null
    }
    var h = parsed.first
    val m = parsed.second
    if (h > 24 || m > 59) return null
    val pm = hasWord(text, "pm", "shaam", "sham", "evening", "raat", "night", "dopahar", "afternoon")
    val am = hasWord(text, "am", "subah", "morning", "savere")
    if (pm && h < 12) h += 12
    if (am && h == 12) h = 0
    if (h == 24) h = 0
    return Pair(h, m)
}

private fun reminderLabel(text: String): String {
    val noNumbers = text.replace(Regex("\\d+(\\s*[:.]\\s*\\d+)?"), " ")
    val s = stripWords(
        noNumbers,
        listOf(
            "remind", "me", "reminder", "yaad", "dilao", "dilana", "dila", "to", "at", "in", "for",
            "minute", "minutes", "min", "mins", "baad", "later", "baje", "am", "pm", "subah", "shaam",
            "raat", "kal", "aaj", "ghante", "ghanta", "hours", "hour", "set", "karo", "kar", "ka",
            "ki", "ke", "mujhe", "johan", "please", "alarm", "timer"
        )
    )
    return if (s.isBlank()) "Johan reminder" else s.take(60)
}

fun alarmCommand(context: Context, text: String): String {
    val isTimer = hasWord(text, "timer")
    val isReminder = anyOf(text, "remind", "yaad dil")
    val rel = Regex("(\\d+)\\s*(minutes?|mins?|min|ghante|ghanta|hours?|hrs?|hr|seconds?|secs?|second)")
        .find(text)
    val relativeWords = anyOf(text, "baad", "later", " in ")
    if (isTimer || (rel != null && relativeWords)) {
        if (rel == null) return "Kitni der ka timer? Jaise: 10 minute ka timer."
        val n = rel.groupValues[1].toInt()
        val unit = rel.groupValues[2]
        val seconds = when {
            unit.startsWith("sec") -> n
            unit.startsWith("h") || unit.startsWith("g") -> n * 3600
            else -> n * 60
        }.coerceIn(1, 86400)
        val label = if (isReminder) reminderLabel(text) else "Johan timer"
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return try {
            context.startActivity(newTask(i))
            "Timer ka request bheja: $n $unit. Clock app mein ek baar check kar lena."
        } catch (e: Exception) {
            "Clock app nahi mili."
        }
    }
    val t = parseClock(text)
        ?: return "Kis samay ka alarm? Jaise: kal subah 6 baje alarm, ya alarm 7:30 pm."
    val label = if (isReminder) reminderLabel(text) else "Johan alarm"
    val i = Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, t.first)
        .putExtra(AlarmClock.EXTRA_MINUTES, t.second)
        .putExtra(AlarmClock.EXTRA_MESSAGE, label)
        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
    return try {
        context.startActivity(newTask(i))
        "Clock app khol di hai, time ${fmtClock(t.first, t.second)}. Time sahi ho to save kar do."
    } catch (e: Exception) {
        "Clock app nahi mili."
    }
}
