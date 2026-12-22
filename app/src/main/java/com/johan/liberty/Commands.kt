package com.johan.liberty

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun has(text: String, vararg words: String): Boolean = words.any { text.contains(it) }

fun handleCommand(context: Context, raw: String): String {
    val text = raw.lowercase(Locale.ROOT).replace("-", " ").trim()
    return when {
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
        has(text, "open", "launch", "kholo", "khol") -> openApp(context, text)
        has(text, "play", "music", "gaana", "song", "chalao") -> {
            mediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY)
            "Chala diya. Kuch na baje to pehle music app kholo."
        }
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

private fun openApp(context: Context, text: String): String {
    var name = text
    for (w in listOf("open", "launch", "start", "kholo", "khol", "karo", "app", "ko", "please", "johan")) {
        name = name.replace(Regex("\\b$w\\b"), " ")
    }
    name = name.trim().replace(Regex("\\s+"), " ")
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
