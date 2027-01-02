package com.johan.liberty

import android.content.Context
import java.util.Locale

private class Fallacy(val name: String, val regex: Regex, val note: String)

private val fallacies = listOf(
    Fallacy(
        "Sab ya koi nahi (hasty generalization)",
        Regex("\\b(sab log|sabhi|sab kuch|hamesha|kabhi nahi|koi nahi|everyone|everybody|always|never|nobody|all of them|every single)\\b"),
        "Ek-do udaharan se poore samuh par nishkarsh. 'Aksar' ya 'kai baar' zyada sahi ho sakta hai."
    ),
    Fallacy(
        "Vyakti par hamla (ad hominem)",
        Regex("\\b(pagal|bewakoof|idiot|stupid|moorkh|nalayak|fool|dumb)\\b"),
        "Tark ki jagah insaan par hamla. Baat ko aur insaan ko alag rakhna chahiye."
    ),
    Fallacy(
        "Sirf do raaste (false dilemma)",
        Regex("(ya to .+ ya |either .+ or |sirf do raste|only two options)"),
        "Beech ke ya teesre raaste ko nazar-andaaz karna."
    ),
    Fallacy(
        "Phisalti dhalaan (slippery slope)",
        Regex("(phir to .+ hi|fir to .+ hi|isse to .+ ho jayega|next thing you know|will lead to the end)"),
        "Ek kadam se bure anjaam tak seedha chhalaang, beech ke saboot ke bina."
    ),
    Fallacy(
        "Sab karte hain (bandwagon)",
        Regex("\\b(sab karte hain|sab maante hain|everyone does|everyone knows|most people believe|popular hai isliye|trending hai isliye)\\b"),
        "Zyada log maante hain, isliye sahi hai, ye zaroori nahi."
    ),
    Fallacy(
        "Adhikar ka sahara (appeal to authority)",
        Regex("\\b(scientist ne kaha|expert kehte hain|experts say|doctor ne kaha hai|research kehti hai|studies show)\\b"),
        "Source poochho: kaunsa study, kitne logon par, aur kya sab expert sehmat hain?"
    ),
    Fallacy(
        "Pehle-baad ko wajah samajhna (post hoc)",
        Regex("(iske baad hi .+ hua|uske baad .+ hua isliye|because it happened after)"),
        "Do cheezon ka saath ya kramik hona wajah ka saboot nahi."
    ),
    Fallacy(
        "Bhaavnaon se apeal",
        Regex("(socho .+ ka kya hoga|think of the children|sharam aani chahiye|tumhe sharam)"),
        "Bhaavnayein ahem hain, par wo saboot ki jagah nahi le sakti."
    ),
    Fallacy(
        "Doosra mudda (whataboutism)",
        Regex("\\b(aur wo jab|tab kahan the|what about)\\b"),
        "Mudda badalkar doosre ki galti dikhana asli sawal ka jawab nahi hai."
    ),
    Fallacy(
        "Putla khada karna (strawman)",
        Regex("(tum to chahte ho ki|so you're saying|matlab tum kehna chahte ho)"),
        "Doosre ki baat ko tod-marodkar kamzor banakar hatana."
    ),
    Fallacy(
        "Gol tark (circular reasoning)",
        Regex("(kyunki wahi|isliye sach hai kyunki|true because it is true)"),
        "Jo baat sabit karni hai, wahi tark mein maan li gayi."
    )
)

private val stopWords = setOf(
    "kya", "hai", "hain", "ka", "ki", "ke", "ko", "mein", "me", "se", "par", "pe", "aur", "ya", "to", "toh",
    "ho", "hota", "hoti", "kaise", "kyun", "kyu", "kaun", "batao", "bataiye", "samjhao", "samjhaiye",
    "explain", "tell", "about", "what", "is", "are", "the", "and", "of", "in", "on", "for", "how", "why",
    "who", "mujhe", "mere", "meri", "aap", "tum", "please", "simple", "main", "mai", "ek", "ye", "yeh",
    "wo", "woh", "iska", "uska", "isme", "kar", "karo", "kare", "sakte", "sakta", "chahiye", "hoga", "hogi",
    "give", "can", "you", "does", "mean", "matlab", "bare", "baare", "bataye", "doom", "jarvis", "selfy"
)

private val jokes = listOf(
    "Ek psychologist ne dost se kaha: 'Tumhara confirmation bias kaam kar raha hai.' Dost bola: 'Mujhe pata tha tum yahi kahoge.'",
    "Meri yaadashta bahut achchi hai. Bas ye yaad nahi rehta ki kya yaad rakhna tha.",
    "Hum 'main sochkar faisla karta hoon' kehte hain, aur aksar wahi sochte hain jo pehle se soch rakha tha."
)

class OfflineBrain(private val context: Context) {

    private val topics: List<Topic> by lazy { loadTopics(context).first }
    private var lastTopic: Topic? = null
    private var lastSection = -1
    private var lastLesson: Lesson? = null

    fun answer(question: String, debate: Boolean): String {
        if (debate) return debateOffline(question)
        val text = question.lowercase(Locale.ROOT).trim()
        smallTalk(text)?.let { return it }
        followUp(text)?.let { return it }
        lessonAnswer(text)?.let { return it }
        knowledge(text)?.let { return it }
        return notFound()
    }

    // ---------- chhoti baat-cheet ----------

    private fun smallTalk(t: String): String? {
        return when {
            Regex("^(hi+|hello|hey|namaste|namaskar|salam|hii+)\\b").containsMatchIn(t) ->
                "Namaste. Main Doom hoon. Bataiye, kya jaanna hai? Psychology, cognitive biases, personality, ya tark-bahas?"
            Regex("\\b(thanks|thank you|shukriya|dhanyavad|thx)\\b").containsMatchIn(t) ->
                "Koi baat nahi. Aur kuch poochna ho to bataiye."
            Regex("(kaun ho|kaun hai tu|who are you|tum kaun|apna naam)").containsMatchIn(t) ->
                "Main Doom hoon, aapka personal assistant. Phone chala sakta hoon, psychology padha sakta hoon, aur baat-cheet kar sakta hoon. Online mode mein meri samajh kaafi behtar hoti hai."
            Regex("(kaise ho|how are you|kya haal)").containsMatchIn(t) ->
                "Theek hoon, dhyaan se sun raha hoon. Aap batao."
            Regex("\\b(joke|mazak|chutkula)\\b").containsMatchIn(t) ->
                jokes.random()
            Regex("(kya kar sakte|what can you do|help|madad|kya kya)").containsMatchIn(t) ->
                capabilities()
            else -> null
        }
    }

    private fun capabilities(): String =
        "Offline mein main ye kar sakta hoon: Psychology Academy ke topics aur cognitive biases samjhana, " +
            "aapke follow-up sawal ('aur batao', 'example do') sambhalna, tark ki aam galtiyan pakadna (Debate mode), " +
            "aur phone ke commands chalana. " +
            "Internet aur API key ke saath mera online mode khule sawalon ke jawab, gehri tark-bahas aur har vishay par baat-cheet kar sakta hai. " +
            "Offline mein main poori AI jaisa nahi hoon."

    // ---------- follow-up sawal ----------

    private fun followUp(t: String): String? {
        if (t.split(" ").size > 6) return null
        val topic = lastTopic
        if (topic != null) {
            if (Regex("\\b(aur batao|aur|more|continue|aage|next|agla|phir|then)\\b").containsMatchIn(t)) {
                val next = lastSection + 1
                return if (next < topic.sections.size) {
                    format(topic, next)
                } else {
                    "Is topic ke saare hisse ho gaye. Psychology Academy mein iska Quiz aur Cards tab bhi dekh sakte ho."
                }
            }
            if (Regex("\\b(example|udaharan|udahran|misal)\\b").containsMatchIn(t)) {
                val idx = topic.sections.indexOfFirst { it.heading.lowercase(Locale.ROOT).contains("example") }
                if (idx >= 0) return format(topic, idx)
            }
            if (Regex("\\b(saral|asaan|easy|short|chhota)\\b").containsMatchIn(t) && lastSection >= 0) {
                return simplify(topic.sections[lastSection].body)
            }
        }
        val lesson = lastLesson
        if (lesson != null && Regex("\\b(example|udaharan|misal)\\b").containsMatchIn(t)) {
            return "${lesson.title} ka udaharan: ${lesson.example}"
        }
        return null
    }

    private fun simplify(body: String): String {
        val sentences = body.split(". ").filter { it.isNotBlank() }
        return "Seedhe shabdon mein: " + sentences.take(2).joinToString(". ") + "."
    }

    // ---------- gyaan (Bias lessons aur Psychology Academy) ----------

    private fun lessonAnswer(t: String): String? {
        val tt = t.replace("-", " ")
        val l = lessons.firstOrNull {
            val title = it.title.lowercase(Locale.ROOT).replace("-", " ")
            val first = title.substringBefore(" ")
            tt.contains(title) || (first.length >= 5 && tt.contains(first))
        } ?: return null
        lastLesson = l
        lastTopic = null
        lastSection = -1
        return "${l.title}\n\n${l.summary}\n\nUdaharan: ${l.example}\n\nAap kya kar sakte ho: ${l.tip}\n\n(Offline library se.)"
    }

    private fun tokens(s: String): List<String> =
        s.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length > 2 && it !in stopWords }

    private fun knowledge(t: String): String? {
        val q = tokens(t)
        if (q.isEmpty()) return null
        var bestTopic: Topic? = null
        var bestIdx = -1
        var bestScore = 0
        for (topic in topics) {
            val title = topic.title.lowercase(Locale.ROOT)
            val titleScore = q.count { title.contains(it) } * 5
            for ((i, s) in topic.sections.withIndex()) {
                val head = s.heading.lowercase(Locale.ROOT)
                val body = s.body.lowercase(Locale.ROOT)
                val score = titleScore + q.count { head.contains(it) } * 3 + q.count { body.contains(it) }
                if (score > bestScore) {
                    bestScore = score
                    bestTopic = topic
                    bestIdx = i
                }
            }
        }
        val found = bestTopic ?: return null
        if (bestScore < 4) return null
        lastTopic = found
        lastLesson = null
        return format(found, bestIdx)
    }

    private fun format(topic: Topic, idx: Int): String {
        lastTopic = topic
        lastSection = idx
        val s = topic.sections[idx]
        return "${topic.title}\n${s.heading}\n\n${cut(s.body, 900)}\n\n(Offline library se. 'aur batao' bolo to agla hissa bataunga.)"
    }

    private fun cut(text: String, max: Int): String {
        if (text.length <= max) return text
        val part = text.take(max)
        val end = part.lastIndexOf(". ")
        return if (end > 200) part.take(end + 1) else part
    }

    private fun notFound(): String =
        "Ye sawal mere offline gyaan mein nahi mila. Offline mein main sirf Psychology Academy ke topics " +
            "aur cognitive biases, kuch tayyar baatein aur tark ki galtiyan pakadna jaanta hoon. " +
            "Khule sawalon, alag vishayon aur gehri baat-cheet ke liye online AI mode chahiye " +
            "(internet aur Settings mein API key)."

    // ---------- debate (offline: sirf tark ki aam galtiyan) ----------

    private fun debateOffline(q: String): String {
        val t = q.lowercase(Locale.ROOT)
        val found = fallacies.filter { it.regex.containsMatchIn(t) }
        val sb = StringBuilder()
        sb.append("Debate mode (offline)\n\nAapka daawa:\n").append(q.take(240)).append("\n\n")
        if (found.isEmpty()) {
            sb.append("Meri simple jaanch mein koi saaf logical galti nahi mili. Par iska matlab ye nahi ki tark mazboot hai.\n\n")
        } else {
            sb.append("Jo kamzoriyan dikhi:\n")
            for (f in found) sb.append("- ").append(f.name).append(": ").append(f.note).append("\n")
            sb.append("\n")
        }
        sb.append("Khud se ye sawal poochho:\n")
        sb.append("- Is daawe ka saboot kya hai, aur wo kis source se hai?\n")
        sb.append("- Kaunsi baat bina parakhe maan li gayi hai?\n")
        sb.append("- Koi aisa udaharan hai jo iske ulta dikhaye?\n")
        sb.append("- Agar doosra paksh sahi ho, to wo kya kahega?\n\n")
        sb.append("Saaf baat: dono paksh ke poore tark aur antim nishkarsh ke liye online AI mode chahiye. ")
        sb.append("Offline mein main sirf tark ki aam galtiyan pakad sakta hoon.")
        return sb.toString()
    }
}
