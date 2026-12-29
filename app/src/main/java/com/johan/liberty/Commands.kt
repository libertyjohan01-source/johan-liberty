package com.johan.liberty

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.KeyEvent
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val AUDIOMACK = "com.audiomack"

private val numberedSong = Regex(
    "(\\d+)\\s*(?:number|no|nambar|numbar)\\b|\\b(?:number|no)\\s*(\\d+)"
)

private fun has(text: String, vararg words: String): Boolean = words.any { text.contains(it) }

// ---------- confirmation (call, message, private cheezon se pehle) ----------

private object Pending {
    var action: (() -> String)? = null
    var expires: Long = 0
}

private fun ask(prompt: String, action: () -> String): String {
    Pending.action = action
    Pending.expires = System.currentTimeMillis() + 30000
    return "$prompt Haan ya nahi bolo."
}

private fun isYes(text: String): Boolean {
    if (text.split(" ").size > 4) return false
    if (hasWord(text, "nahi", "nahin", "nhi", "no", "nope", "mat", "cancel") || text.contains("नहीं")) return false
    return hasWord(text, "haan", "han", "haa", "ha", "yes", "yeah", "yep", "ok", "okay", "confirm", "karo", "theek", "sahi") ||
        anyOf(text, "kar do", "हाँ", "हां")
}

private fun isNo(text: String): Boolean {
    if (text.split(" ").size > 4) return false
    return hasWord(text, "nahi", "nahin", "nhi", "no", "nope", "mat", "cancel") || text.contains("नहीं")
}

// ---------- main dispatcher ----------

fun handleCommand(context: Context, raw: String): String {
    val text = raw.lowercase(Locale.ROOT).replace("-", " ")
        .replace(
            Regex("\\b(?:(?:hey|hi|ok|okay|hello)\\s+)?(?:doom|jarvis|jarvish|selfy|selfie|johan)\\b"),
            " "
        )
        .replace(Regex("\\s+"), " ")
        .trim()

    val pending = Pending.action
    if (pending != null) {
        Pending.action = null
        if (System.currentTimeMillis() <= Pending.expires) {
            if (isYes(text)) return pending()
            if (isNo(text)) return "Theek hai, cancel kar diya."
        }
    }

    val openWords = has(text, "open", "launch", "kholo", "khol", "खोल")
    val musicWord = has(text, "music", "gaana", "gana", "song", "audiomack")
    val isPause = has(text, "pause", "rok do", "ruk jao", "ruko") ||
        (has(text, "stop", "band", "bandh") && musicWord)

    return when {
        text.contains("whatsapp") && !openWords &&
            Regex("whatsapp\\s+\\S+").containsMatchIn(text) -> whatsapp(context, text)
        text.contains("instagram") && has(text, "message", "msg") -> instagramMessage(context, text)
        Regex("\\bcall\\b").containsMatchIn(text) -> callContact(context, text)
        has(text, "number batao", "number bolo", "phone number", "contact number", "number kya") ->
            contactInfo(context, text)
        has(text, "notification access", "notification permission", "notification ijazat") ->
            openNotifAccess(context)
        has(text, "notification", "नोटिफिकेशन") &&
            has(text, "padho", "read", "sunao", "batao", "kya aaya", "check", "dikhao") -> {
            val app = context.applicationContext
            ask("Aapke latest notifications padh kar sunau? Isme private messages ho sakte hain.") {
                readNotifications(app)
            }
        }
        hasSettingsShortcut(text) -> openSettingsShortcut(context, text)
        has(text, "brightness", "roshni", "ब्राइटनेस") -> brightnessControl(context, text)
        isVolumeText(text) -> volumeControl(context, text)
        has(text, "alarm", "timer", "remind", "yaad dil", "अलार्म") -> alarmCommand(context, text)
        has(text, "torch", "flashlight", "flash light", "tourch", "batti", "टॉर्च") ->
            torchControl(context, text)
        has(text, "all files access", "all file access") -> allFilesAccess(context)
        hasFileSearch(text) -> fileSearch(context, text)
        isBatteryQuery(text) -> batteryInfo(context)
        isRamQuery(text) -> ramInfo(context)
        isStorageQuery(text) -> {
            if (hasWord(text, "memory")) storageInfo() + " " + ramInfo(context) else storageInfo()
        }
        musicWord && numberedSong.containsMatchIn(text) -> {
            val n = numberedSong.find(text)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
            "$n number wala gaana chunna abhi supported nahi hai. Audiomack mein khud chuno. " +
                "Iske liye aage Accessibility ka experiment karna padega."
        }
        isPause -> pauseControl(context)
        has(text, "next", "agla", "skip") -> skipControl(context, true)
        has(text, "previous", "pichla", "pichhla", "pichle", "pichhle", "peeche wala") ->
            skipControl(context, false)
        openWords -> openApp(context, text)
        has(text, "play", "music", "gaana", "gana", "song", "chalao") -> playSong(context, text)
        has(text, "time", "samay", "kitne baje") -> timeText()
        has(text, "date", "tareekh", "aaj kya din") -> dateText()
        has(text, "fact") -> facts[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % facts.size]
        else -> findLesson(text) ?: "Samajh nahi aaya. Dobara bolo, saaf shabdon mein."
    }
}

// ---------- music ----------

private fun isMusicPlaying(context: Context): Boolean {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    return am.isMusicActive
}

private fun mediaKey(context: Context, code: Int) {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

private fun launchAudiomack(context: Context): Boolean {
    val i = context.packageManager.getLaunchIntentForPackage(AUDIOMACK) ?: return false
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(i)
    return true
}

private fun playControl(context: Context): String {
    if (isMusicPlaying(context)) return "Music pehle se chal raha hai."
    val app = context.applicationContext
    val launched = launchAudiomack(context)
    val handler = Handler(Looper.getMainLooper())
    handler.postDelayed({
        mediaKey(app, KeyEvent.KEYCODE_MEDIA_PLAY)
    }, if (launched) 1800L else 0L)
    handler.postDelayed({
        if (!isMusicPlaying(app)) {
            Toast.makeText(
                app,
                "Music shuru nahi hua. Audiomack mein koi gaana khud chalao, phir main control karunga.",
                Toast.LENGTH_LONG
            ).show()
        }
    }, if (launched) 4500L else 2500L)
    return if (launched) {
        "Audiomack khol raha hoon. Play ka signal bhej raha hoon."
    } else {
        "Play ka signal bheja."
    }
}

private fun pauseControl(context: Context): String {
    if (!isMusicPlaying(context)) return "Abhi koi music chal nahi raha."
    mediaKey(context, KeyEvent.KEYCODE_MEDIA_PAUSE)
    val app = context.applicationContext
    Handler(Looper.getMainLooper()).postDelayed({
        if (isMusicPlaying(app)) {
            Toast.makeText(
                app,
                "Music ruka nahi. Audiomack se khud pause karo.",
                Toast.LENGTH_LONG
            ).show()
        }
    }, 1500L)
    return "Pause ka signal bheja."
}

private fun skipControl(context: Context, next: Boolean): String {
    if (!isMusicPlaying(context)) return "Pehle koi gaana chalao. Abhi kuch chal nahi raha."
    mediaKey(
        context,
        if (next) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS
    )
    return if (next) "Agla gaana lagane ka signal bheja." else "Pichla gaana lagane ka signal bheja."
}

private fun openYoutubeSearch(context: Context, q: String) {
    val i = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))
    )
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(i)
}

private fun openAudiomack(context: Context, q: String): String {
    val url = "https://audiomack.com/search?q=" + Uri.encode(q)
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        i.setPackage(AUDIOMACK)
        context.startActivity(i)
        return "Audiomack mein $q dhoondh raha hoon. Gaana khud chunke dabao."
    } catch (e: Exception) {
        i.setPackage(null)
    }
    try {
        context.startActivity(i)
        return "Audiomack ka app link nahi chala. Browser mein $q khol raha hoon."
    } catch (e: Exception) {
        // agle tareeke par jao
    }
    if (launchAudiomack(context)) {
        return "Audiomack khol diya. $q khud search karo."
    }
    return "Audiomack nahi mila."
}

private fun playSong(context: Context, text: String): String {
    val cleaned = text
        .replace("on youtube", " ")
        .replace("on spotify", " ")
        .replace("on audiomack", " ")
    val q = stripWords(
        cleaned,
        listOf(
            "play", "gaana", "gana", "song", "chalao", "chala", "laga", "lagao",
            "karo", "music", "johan", "please", "youtube", "spotify", "audiomack"
        )
    )
    if (q.isEmpty()) return playControl(context)
    if (text.contains("youtube")) {
        return try {
            openYoutubeSearch(context, q)
            "$q ko YouTube par dhoondh raha hoon."
        } catch (e: Exception) {
            "YouTube nahi khul paya."
        }
    }
    if (text.contains("spotify")) {
        return try {
            val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            i.putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            i.putExtra(SearchManager.QUERY, q)
            i.setPackage("com.spotify.music")
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
            "$q Spotify par chalane ki koshish kar raha hoon."
        } catch (e: Exception) {
            "Spotify nahi mila."
        }
    }
    return openAudiomack(context, q)
}

// ---------- time, date, lessons ----------

private fun timeText(): String {
    val c = Calendar.getInstance()
    val h = c.get(Calendar.HOUR_OF_DAY)
    val m = c.get(Calendar.MINUTE)
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "Abhi $h12 baj kar $m minute hue hain."
}

private fun dateText(): String {
    val f = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("en", "IN"))
    return "Aaj ${f.format(Date())} hai."
}

private fun findLesson(text: String): String? {
    val l = lessons.firstOrNull {
        val t = it.title.lowercase(Locale.ROOT).replace("-", " ")
        val first = t.substringBefore(" ")
        text.contains(t) || (first.length >= 4 && text.contains(first))
    } ?: return null
    return "${l.title}. ${l.summary} Example. ${l.example} ${l.tip}"
}

// ---------- apps ----------

private fun openApp(context: Context, text: String): String {
    val name = stripWords(
        text,
        listOf("open", "launch", "start", "kholo", "khol", "karo", "app", "ko", "please", "johan")
    )
    if (name.isEmpty()) return "Kaunsa app? Naam batao."
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val apps = pm.queryIntentActivities(intent, 0)
    val match = apps.firstOrNull {
        it.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(name)
    } ?: apps.firstOrNull {
        val l = it.loadLabel(pm).toString().lowercase(Locale.ROOT)
        l.length >= 3 && name.contains(l)
    }
    if (match == null) return "Mujhe $name naam ka app nahi mila."
    val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
        ?: return "Ye app khul nahi sakta."
    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(launch)
    return "${match.loadLabel(pm)} khol raha hoon."
}

// ---------- WhatsApp, calls, contacts (sab pehle confirm karte hain) ----------

private fun launchWhatsapp(app: Context, number: String, msg: String): String {
    val url = "https://wa.me/$number" + if (msg.isNotEmpty()) "?text=" + Uri.encode(msg) else ""
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        i.setPackage("com.whatsapp")
        app.startActivity(i)
    } catch (e: Exception) {
        i.setPackage(null)
        try {
            app.startActivity(i)
        } catch (e2: Exception) {
            return "WhatsApp nahi khul paya."
        }
    }
    return "Chat khol di. Bhejna ho to khud send dabao."
}

private fun whatsapp(context: Context, text: String): String {
    val full = Regex("whatsapp\\s+(.+?)\\s+(?:message|saying|say|msg)\\s+(.+)").find(text)
    val who: String
    val msg: String
    if (full != null) {
        who = stripWords(full.groupValues[1], listOf("to", "ko", "par", "pe"))
        msg = full.groupValues[2].trim()
    } else {
        who = stripWords(text.substringAfter("whatsapp"), listOf("to", "ko", "par", "pe"))
        msg = ""
    }
    if (who.isEmpty()) return "Kisko? Naam ya number batao."
    val name: String
    val number: String
    if (isNumber(who)) {
        name = who
        number = normalize(who)
    } else {
        if (!hasContacts(context)) {
            askContacts(context)
            return "Contacts ki ijazat do, phir wahi command dobara bolo."
        }
        val c = contactLookup(context, who) ?: return "$who naam ka contact nahi mila."
        name = c.first
        number = c.second
    }
    val app = context.applicationContext
    val prompt = if (msg.isEmpty()) {
        "$name ki WhatsApp chat kholun?"
    } else {
        "$name ko WhatsApp par ye likhkar chat kholun: $msg."
    }
    return ask(prompt) { launchWhatsapp(app, number, msg) }
}

private fun callContact(context: Context, text: String): String {
    val who = stripWords(
        text,
        listOf("call", "karo", "kar", "ko", "to", "dial", "please", "johan", "lagao", "phone")
    )
    if (who.isEmpty()) return "Kisko? Naam ya number batao."
    val name: String
    val number: String
    if (isNumber(who)) {
        name = who
        number = normalize(who)
    } else {
        if (!hasContacts(context)) {
            askContacts(context)
            return "Contacts ki ijazat do, phir wahi command dobara bolo."
        }
        val c = contactLookup(context, who) ?: return "$who naam ka contact nahi mila."
        name = c.first
        number = c.second
    }
    val app = context.applicationContext
    return ask("$name ko call lagane ke liye dialer kholun?") {
        try {
            val i = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+$number"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(i)
            "Dialer khol diya. Call lagane ke liye khud dabao."
        } catch (e: Exception) {
            "Dialer nahi khul paya."
        }
    }
}

private fun contactInfo(context: Context, text: String): String {
    val who = stripWords(
        text,
        listOf(
            "ka", "ki", "ke", "number", "batao", "bolo", "kya", "hai", "phone", "contact",
            "mera", "meri", "johan", "please", "what", "is", "the", "of", "tell", "me", "give"
        )
    )
    if (who.isEmpty()) return "Kiska number? Naam batao."
    if (!hasContacts(context)) {
        askContacts(context)
        return "Contacts ki ijazat do, phir wahi command dobara bolo."
    }
    val c = contactLookup(context, who) ?: return "$who naam ka contact nahi mila."
    return ask("${c.first} ka number bolkar sunau?") {
        "${c.first} ka number: +" + c.second.chunked(1).joinToString(" ")
    }
}

private fun instagramMessage(context: Context, text: String): String {
    val msg = Regex("\\b(?:message|msg|saying|say)\\s+(.+)").find(text)?.groupValues?.get(1)?.trim()
    if (msg.isNullOrEmpty()) return "Message bhi bolo. Jaise: instagram message hello."
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("johan", msg))
    val i = context.packageManager.getLaunchIntentForPackage("com.instagram.android")
        ?: return "Instagram nahi mila."
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(i)
    return "Message copy kar diya. Instagram mein chat kholkar paste karo aur bhejo."
}
