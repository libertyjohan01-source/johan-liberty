package com.johan.liberty

import android.Manifest
import android.app.Activity
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.MediaStore
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun has(text: String, vararg words: String): Boolean = words.any { text.contains(it) }

fun handleCommand(context: Context, raw: String): String {
    val text = raw.lowercase(Locale.ROOT).replace("-", " ").trim()
    val openWords = has(text, "open", "launch", "kholo", "khol")
    return when {
        text.contains("whatsapp") && !openWords &&
            Regex("whatsapp\\s+\\S+").containsMatchIn(text) -> whatsapp(context, text)
        text.contains("instagram") && has(text, "message", "msg") -> instagramMessage(context, text)
        Regex("\\bcall\\b").containsMatchIn(text) -> callContact(context, text)
        has(text, "pause", "stop music", "ruk jao") -> {
            mediaKey(context, KeyEvent.KEYCODE_MEDIA_PAUSE)
            "Roka."
        }
        has(text, "next", "agla gaana", "skip") -> {
            mediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
            "Agla."
        }
        has(text, "previous", "pichla") -> {
            mediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "Pichla."
        }
        openWords -> openApp(context, text)
        has(text, "play", "music", "gaana", "song", "chalao") -> playSong(context, text)
        has(text, "volume up", "volume badhao", "awaaz badhao", "louder") -> {
            volume(context, true)
            "Theek hai."
        }
        has(text, "volume down", "volume kam", "awaaz kam", "quieter") -> {
            volume(context, false)
            "Theek hai."
        }
        has(text, "time", "samay", "kitne baje") -> timeText()
        has(text, "date", "tareekh", "aaj kya din") -> dateText()
        has(text, "fact") -> facts[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % facts.size]
        else -> findLesson(text) ?: "Samajh nahi aaya. Dobara bolo, saaf shabdon mein."
    }
}

private fun mediaKey(context: Context, code: Int) {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

private fun volume(context: Context, up: Boolean) {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val dir = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
    repeat(2) {
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
    }
}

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

private fun stripWords(input: String, words: List<String>): String {
    var s = input
    for (w in words) {
        s = s.replace(Regex("\\b$w\\b"), " ")
    }
    return s.trim().replace(Regex("\\s+"), " ")
}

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

private fun isNumber(who: String): Boolean {
    val digits = who.replace(Regex("[^0-9]"), "")
    return who.matches(Regex("[0-9 +\\-]+")) && digits.length >= 8
}

private fun normalize(raw: String): String {
    var d = raw.replace(Regex("[^0-9]"), "")
    if (d.startsWith("0")) d = d.drop(1)
    if (d.length == 10) d = "91$d"
    return d
}

private fun hasContacts(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

private fun askContacts(context: Context) {
    (context as? Activity)?.requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 77)
}

private fun contactNumber(context: Context, name: String): String? {
    val cursor = context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
        arrayOf("%$name%"),
        null
    ) ?: return null
    cursor.use {
        if (it.moveToFirst()) {
            val n = it.getString(0) ?: return null
            return normalize(n)
        }
    }
    return null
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
    val number: String
    if (isNumber(who)) {
        number = normalize(who)
    } else {
        if (!hasContacts(context)) {
            askContacts(context)
            return "Contacts ki ijazat do, phir wahi command dobara bolo."
        }
        number = contactNumber(context, who) ?: return "$who naam ka contact nahi mila."
    }
    val url = "https://wa.me/$number" + if (msg.isNotEmpty()) "?text=" + Uri.encode(msg) else ""
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        i.setPackage("com.whatsapp")
        context.startActivity(i)
    } catch (e: Exception) {
        i.setPackage(null)
        try {
            context.startActivity(i)
        } catch (e2: Exception) {
            return "WhatsApp nahi khul paya."
        }
    }
    return "Chat khol di. Bhejna ho to khud send dabao."
}

private fun callContact(context: Context, text: String): String {
    val who = stripWords(
        text,
        listOf("call", "karo", "kar", "ko", "to", "dial", "please", "johan", "lagao", "phone")
    )
    if (who.isEmpty()) return "Kisko? Naam ya number batao."
    val number: String
    if (isNumber(who)) {
        number = normalize(who)
    } else {
        if (!hasContacts(context)) {
            askContacts(context)
            return "Contacts ki ijazat do, phir wahi command dobara bolo."
        }
        number = contactNumber(context, who) ?: return "$who naam ka contact nahi mila."
    }
    val i = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+$number"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(i)
    return "Dialer khol diya. Call lagane ke liye khud dabao."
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
        i.setPackage("com.audiomack")
        context.startActivity(i)
        return "Audiomack mein $q dhoondh raha hoon. Gaana chunke dabao."
    } catch (e: Exception) {
        i.setPackage(null)
    }
    try {
        context.startActivity(i)
        return "Audiomack ka app link nahi chala. Browser mein $q khol raha hoon."
    } catch (e: Exception) {
        // agle tareeke par jao
    }
    val launch = context.packageManager.getLaunchIntentForPackage("com.audiomack")
        ?: return "Audiomack nahi mila."
    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(launch)
    return "Audiomack khol diya. Gaana khud search karo."
}

private fun playSong(context: Context, text: String): String {
    val cleaned = text
        .replace("on youtube", " ")
        .replace("on spotify", " ")
        .replace("on audiomack", " ")
    val q = stripWords(
        cleaned,
        listOf(
            "play", "gaana", "song", "chalao", "chala", "laga", "lagao",
            "karo", "music", "johan", "please", "youtube", "spotify", "audiomack"
        )
    )
    if (q.isEmpty()) {
        mediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY)
        return "Chala diya. Kuch na baje to pehle Audiomack kholo."
    }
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
