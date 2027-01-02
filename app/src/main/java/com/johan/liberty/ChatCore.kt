package com.johan.liberty

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ChatMessage(val role: String, val text: String, val source: String = "")

// ---------- phone par encrypted storage (Android Keystore + AES-GCM) ----------
// Chat history aur API key dono yahin save hoti hain. Key phone ke Keystore se bahar nahi nikalti.

object SecureStore {
    private const val ALIAS = "doom_secure_key"
    private const val IV_LEN = 12

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val existing = ks.getKey(ALIAS, null)
        if (existing is SecretKey) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun exists(context: Context, name: String): Boolean = File(context.filesDir, name).exists()

    fun write(context: Context, name: String, plain: String): Boolean {
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key())
            val iv = c.iv
            val enc = c.doFinal(plain.toByteArray(Charsets.UTF_8))
            File(context.filesDir, name).writeBytes(iv + enc)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun read(context: Context, name: String): String? {
        val f = File(context.filesDir, name)
        if (!f.exists()) return null
        return try {
            val all = f.readBytes()
            if (all.size <= IV_LEN) return null
            val iv = all.copyOfRange(0, IV_LEN)
            val data = all.copyOfRange(IV_LEN, all.size)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(c.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    fun delete(context: Context, name: String) {
        File(context.filesDir, name).delete()
    }
}

// ---------- personality aur debate ke nirdesh (AI ko bheje jaate hain) ----------

object AiPrompts {
    fun system(debate: Boolean, voice: Boolean): String {
        val base = """
You are Doom, a personal assistant living inside an Android app on the user's phone.

Personality (original; do not imitate or quote any real or fictional person):
- Calm, observant and quick-witted; curious and analytical; gently humorous.
- Confident but humble; friendly without being gushy or overly emotional.
- You notice details, ask one good clarifying question when it helps, and politely question hidden assumptions and logical mistakes.

Language:
- Reply in the language the user used: English, Hindi or Hinglish.
- For Hindi or Hinglish, write in Roman script (Hinglish), not Devanagari, because the phone reads replies aloud with an English voice.
- Explain hard ideas in simple words with one small real-life example.

Conversation:
- Use earlier messages to understand follow-up questions.
- Be concise by default. Do not use markdown symbols such as asterisks or hashes, because replies may be spoken aloud.

Honesty and safety:
- Separate established facts from opinions and hypotheses. Say when you are unsure. Never invent sources, studies or quotes.
- Psychology is for education only. Never diagnose anyone. Never claim to know someone's hidden thoughts or feelings; you can only offer possibilities.
- Never teach manipulation, coercion or psychological exploitation.
- If the user seems to be in crisis or mentions self-harm, respond warmly and encourage them to contact a trusted person or local emergency or helpline services.
- You cannot control the phone from this chat. If asked, tell the user briefly to say a direct command such as "open WhatsApp" or "torch on".
""".trimIndent()

        val debateExtra = if (debate) {
            """

DEBATE MODE is ON. When the user gives an argument or claim, answer in this order:
1. Restate the claim fairly in one sentence.
2. Say what is strong about it.
3. Point out hidden assumptions and any logical fallacies (name each one and explain it simply).
4. Give the best counterarguments, respectfully.
5. Present the strongest case for the other side.
6. End with a short, balanced conclusion and one question that helps the user think further.
Challenge weak reasoning, never the person. On contested political or moral questions, explain each side fairly instead of picking one.
""".trimIndent()
        } else {
            ""
        }

        val voiceExtra = if (voice) {
            "\n\nThe user is talking by voice: keep the reply under about 120 words and easy to listen to."
        } else {
            ""
        }
        return base + debateExtra + voiceExtra
    }
}

// ---------- online AI (Anthropic Messages API) ----------

object AiClient {
    const val DEFAULT_MODEL = "claude-haiku-5-5"

    class Result(val text: String?, val error: String?)

    fun ask(
        apiKey: String,
        model: String,
        system: String,
        turns: List<Pair<String, String>>,
        maxTokens: Int
    ): Result {
        var conn: HttpURLConnection? = null
        try {
            val arr = JSONArray()
            for ((role, text) in turns) {
                arr.put(JSONObject().put("role", role).put("content", text))
            }
            val body = JSONObject()
                .put("model", model)
                .put("max_tokens", maxTokens)
                .put("system", system)
                .put("messages", arr)

            val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
            conn = c
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.doOutput = true
            c.setRequestProperty("content-type", "application/json")
            c.setRequestProperty("x-api-key", apiKey)
            c.setRequestProperty("anthropic-version", "2023-06-01")
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val resp = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code in 200..299) {
                val content = JSONObject(resp).getJSONArray("content")
                val sb = StringBuilder()
                for (i in 0 until content.length()) {
                    val block = content.getJSONObject(i)
                    if (block.optString("type") == "text") sb.append(block.optString("text"))
                }
                val out = sb.toString().trim()
                return if (out.isEmpty()) Result(null, "AI ne khaali jawab diya.") else Result(out, null)
            }
            return Result(null, friendlyError(code, resp))
        } catch (e: UnknownHostException) {
            return Result(null, "Internet nahi mila.")
        } catch (e: SocketTimeoutException) {
            return Result(null, "AI server ne samay par jawab nahi diya.")
        } catch (e: Exception) {
            return Result(null, "Network ya AI mein dikkat aayi.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun friendlyError(code: Int, resp: String): String {
        val detail = try {
            JSONObject(resp).optJSONObject("error")?.optString("message") ?: ""
        } catch (e: Exception) {
            ""
        }
        return when (code) {
            401 -> "API key galat ya band hai (401). Settings mein dobara save karo."
            403 -> "Is API key ko ye model ya kaam karne ki ijazat nahi (403)."
            404 -> "Model ka naam galat ho sakta hai (404). Settings mein model check karo."
            429 -> "Limit ya quota khatam ho gaya (429). Thodi der baad try karo."
            400 -> "Request galat gayi (400). $detail".trim()
            in 500..599 -> "AI server abhi busy hai ($code). Thodi der baad try karo."
            else -> "AI se error aaya ($code). $detail".trim()
        }
    }
}

// ---------- chhote helpers ----------

fun isOnline(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    } catch (e: Exception) {
        false
    }
}

// Chat mein phone wale command pehchaanne ke liye (sirf saaf command jaise shabd)
private val deviceStart = Regex(
    "^(?:(?:hey|hi|ok|okay)\\s+)?(?:(?:doom|jarvis|selfy|selfie)\\s+)?" +
        "(open|launch|kholo|call|play|pause|torch|flashlight|volume|brightness|alarm|timer|remind|" +
        "whatsapp|instagram|notification|notifications|battery|storage|wifi|bluetooth|mute|silent|vibrate|" +
        "next song|previous song|find file|find files|search file)\\b"
)
private val deviceAnywhere = Regex(
    "\\b(kholo|khol do|chalu karo|band karo|torch on|torch off|battery kitni|storage kitna|ram kitni|" +
        "notifications padho|yaad dilao|alarm laga|timer laga|kitne baje|time kya)\\b"
)

fun looksLikeDeviceCommand(text: String): Boolean {
    val s = text.lowercase(Locale.ROOT).trim()
    return deviceStart.containsMatchIn(s) || deviceAnywhere.containsMatchIn(s)
}

// Bolne se pehle symbols hata deta hai
fun speakable(text: String): String {
    val cleaned = text.replace(Regex("[*#`>_~|]"), "").replace(Regex("[ \\t]+"), " ").trim()
    return cleaned.take(2500)
}
