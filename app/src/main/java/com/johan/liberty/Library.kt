package com.johan.liberty

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private val LBg = Color(0xFF0B0B0F)
private val LCard = Color(0xFF1C0E14)
private val LAccent = Color(0xFFFF2E4D)

data class Flash(val q: String, val a: String)
data class Mcq(val q: String, val options: List<String>, val answer: Int, val explain: String)
data class Sec(val heading: String, val body: String)
data class CaseStudy(val title: String, val text: String)
data class Topic(
    val id: String,
    val cat: String,
    val order: Int,
    val title: String,
    val sections: List<Sec>,
    val flashcards: List<Flash>,
    val mcqs: List<Mcq>,
    val shortQ: List<String>,
    val longQ: List<String>,
    val thinkQ: List<String>,
    val researchers: List<String>,
    val books: List<String>,
    val cases: List<CaseStudy>,
    val mindmap: String
)

data class Category(val code: String, val name: String, val titles: List<String>)

val libraryPlan = listOf(
    Category(
        "A", "Personality Psychology",
        listOf(
            "Definition of Personality and Study of Personality",
            "Psychodynamic Theories of Personality",
            "Trait Theories",
            "Behavioral Theories",
            "Humanistic Theories",
            "Social-Cognitive Theories",
            "Personality Development",
            "Personality Assessment"
        )
    ),
    Category(
        "B", "Developmental Psychology",
        listOf(
            "Theories of Child Development",
            "Stages of Child Development",
            "Cognitive Development",
            "Emotional and Social Development",
            "Adolescent Development",
            "Adult Development",
            "Aging and Lifespan Development",
            "Nature vs. Nurture"
        )
    ),
    Category(
        "C", "Clinical Psychology and Mental Health",
        listOf(
            "Definition of Psychopathology",
            "Introduction to Mental Health",
            "Understanding Psychological Disorders",
            "Anxiety and Stress",
            "Mood and Emotional Disorders",
            "Psychological Assessment",
            "Introduction to Psychotherapy",
            "Major Approaches to Psychological Treatment",
            "Mental Health Awareness and Wellbeing"
        )
    ),
    Category(
        "D", "Applied Psychology",
        listOf(
            "Motivation and Job Satisfaction",
            "Communication and Leadership",
            "Organizational Psychology",
            "Social Psychology in Everyday Life",
            "Educational Psychology",
            "Sports Psychology",
            "Consumer Psychology",
            "Stress Management",
            "Conflict Resolution"
        )
    ),
    Category(
        "E", "Neuropsychology and Biological Foundations",
        listOf(
            "Central and Peripheral Nervous System",
            "Neurons, Synapses and Neurotransmitters",
            "Brain Structure and Functions",
            "Brain and Behavior",
            "Biological Foundations of Emotions",
            "Sleep and Consciousness",
            "Hormones and Behavior",
            "Neuroplasticity",
            "Genetics and Behavior"
        )
    ),
    Category(
        "F", "Cognitive Psychology",
        listOf(
            "Memory: Storage, Retrieval and Forgetting",
            "Thinking and Problem Solving",
            "Language and Communication",
            "Attention and Perception",
            "Learning and Conditioning",
            "Decision Making",
            "Reasoning and Intelligence",
            "Cognitive Biases",
            "Creativity"
        )
    )
)

private fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    val out = mutableListOf<String>()
    for (i in 0 until length()) {
        out.add(optString(i))
    }
    return out
}

private fun parseTopic(o: JSONObject): Topic {
    val secs = mutableListOf<Sec>()
    val sa = o.optJSONArray("sections")
    if (sa != null) {
        for (i in 0 until sa.length()) {
            val s = sa.getJSONObject(i)
            secs.add(Sec(s.optString("h"), s.optString("t")))
        }
    }
    val flashes = mutableListOf<Flash>()
    val fa = o.optJSONArray("flashcards")
    if (fa != null) {
        for (i in 0 until fa.length()) {
            val f = fa.getJSONObject(i)
            flashes.add(Flash(f.optString("q"), f.optString("a")))
        }
    }
    val mcqs = mutableListOf<Mcq>()
    val ma = o.optJSONArray("mcq")
    if (ma != null) {
        for (i in 0 until ma.length()) {
            val m = ma.getJSONObject(i)
            mcqs.add(
                Mcq(
                    m.optString("q"),
                    m.optJSONArray("o").strings(),
                    m.optInt("a"),
                    m.optString("e")
                )
            )
        }
    }
    val cases = mutableListOf<CaseStudy>()
    val ca = o.optJSONArray("cases")
    if (ca != null) {
        for (i in 0 until ca.length()) {
            val c = ca.getJSONObject(i)
            cases.add(CaseStudy(c.optString("title"), c.optString("text")))
        }
    }
    return Topic(
        id = o.getString("id"),
        cat = o.getString("cat"),
        order = o.optInt("order", 0),
        title = o.getString("title"),
        sections = secs,
        flashcards = flashes,
        mcqs = mcqs,
        shortQ = o.optJSONArray("short").strings(),
        longQ = o.optJSONArray("long").strings(),
        thinkQ = o.optJSONArray("think").strings(),
        researchers = o.optJSONArray("researchers").strings(),
        books = o.optJSONArray("books").strings(),
        cases = cases,
        mindmap = o.optString("mindmap")
    )
}

fun loadTopics(context: Context): Pair<List<Topic>, List<String>> {
    val topics = mutableListOf<Topic>()
    val errors = mutableListOf<String>()
    val names = context.assets.list("library") ?: emptyArray()
    for (name in names.sorted()) {
        if (!name.endsWith(".json")) continue
        try {
            val text = context.assets.open("library/$name").bufferedReader().use { it.readText() }
            topics.add(parseTopic(JSONObject(text)))
        } catch (e: Exception) {
            errors.add("$name: ${e.message}")
        }
    }
    return Pair(topics, errors)
}

class Progress(context: Context) {
    private val prefs = context.getSharedPreferences("johan_lib", Context.MODE_PRIVATE)

    fun done(): Set<String> = (prefs.getStringSet("done", null) ?: emptySet()).toSet()
    fun saveDone(s: Set<String>) {
        prefs.edit().putStringSet("done", s).apply()
    }

    fun marks(): Set<String> = (prefs.getStringSet("bm", null) ?: emptySet()).toSet()
    fun saveMarks(s: Set<String>) {
        prefs.edit().putStringSet("bm", s).apply()
    }

    fun best(id: String): Int = prefs.getInt("best_$id", -1)
    fun saveBest(id: String, value: Int) {
        if (value > best(id)) {
            prefs.edit().putInt("best_$id", value).apply()
        }
    }

    fun note(id: String): String = prefs.getString("note_$id", "") ?: ""
    fun saveNote(id: String, text: String) {
        prefs.edit().putString("note_$id", text).apply()
    }
}

private fun fullText(t: Topic): String =
    t.title + ".\n" + t.sections.joinToString("\n") { it.heading + ".\n" + it.body }

@Composable
fun LibraryScreen(
    onSpeak: (String) -> Unit,
    onStop: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val loaded = remember { loadTopics(context) }
    val topics = loaded.first
    val errors = loaded.second
    val progress = remember { Progress(context) }
    var done by remember { mutableStateOf(progress.done()) }
    var marks by remember { mutableStateOf(progress.marks()) }
    var catIndex by remember { mutableStateOf<Int?>(null) }
    var openTopic by remember { mutableStateOf<Topic?>(null) }

    BackHandler(enabled = true) {
        onStop()
        when {
            openTopic != null -> openTopic = null
            catIndex != null -> catIndex = null
            else -> onExit()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(LBg)) {
        val t = openTopic
        val c = catIndex
        when {
            t != null -> TopicScreen(
                topic = t,
                done = done.contains(t.id),
                marked = marks.contains(t.id),
                progress = progress,
                onToggleDone = {
                    done = if (done.contains(t.id)) done - t.id else done + t.id
                    progress.saveDone(done)
                },
                onToggleMark = {
                    marks = if (marks.contains(t.id)) marks - t.id else marks + t.id
                    progress.saveMarks(marks)
                },
                onSpeak = onSpeak,
                onStop = onStop,
                onBack = { openTopic = null }
            )
            c != null -> CategoryScreen(
                cat = libraryPlan[c],
                topics = topics,
                done = done,
                marks = marks,
                onOpen = { openTopic = it },
                onBack = { catIndex = null }
            )
            else -> LibraryHome(
                topics = topics,
                errors = errors,
                done = done,
                onCategory = { catIndex = it },
                onOpen = { openTopic = it },
                onBack = onExit
            )
        }
    }
}

@Composable
private fun LibraryHome(
    topics: List<Topic>,
    errors: List<String>,
    done: Set<String>,
    onCategory: (Int) -> Unit,
    onOpen: (Topic) -> Unit,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val hits = if (query.isBlank()) {
        emptyList()
    } else {
        topics.filter { t ->
            t.title.contains(query, ignoreCase = true) ||
                t.sections.any { it.body.contains(query, ignoreCase = true) }
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = LBg)
            ) {
                Text("Wapas")
            }
        }
        item {
            Column {
                Text("Psychology Academy", color = LAccent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${done.size} / ${topics.size} taiyaar topics poore",
                    color = Color.White,
                    fontSize = 14.sp
                )
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Topic ya shabd dhoondho") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors()
            )
        }
        if (errors.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF3A1010))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Ye files padhi nahi ja saki:", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(errors.joinToString("\n"), color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
        if (query.isNotBlank()) {
            if (hits.isEmpty()) {
                item { Text("Kuch nahi mila.", color = Color.White) }
            }
            hits.forEach { t ->
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onOpen(t) },
                        colors = CardDefaults.cardColors(containerColor = LCard)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(t.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(
                                libraryPlan.firstOrNull { it.code == t.cat }?.name ?: "",
                                color = LAccent,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        } else {
            libraryPlan.forEachIndexed { i, cat ->
                val ready = topics.count { it.cat == cat.code }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onCategory(i) },
                        colors = CardDefaults.cardColors(containerColor = LCard)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "${cat.code}. ${cat.name}",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "$ready / ${cat.titles.size} topics taiyaar",
                                color = LAccent,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryScreen(
    cat: Category,
    topics: List<Topic>,
    done: Set<String>,
    marks: Set<String>,
    onOpen: (Topic) -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = LBg)
            ) {
                Text("Wapas")
            }
        }
        item {
            Text(
                "${cat.code}. ${cat.name}",
                color = LAccent,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        }
        cat.titles.forEachIndexed { i, title ->
            val topic = topics.firstOrNull { it.cat == cat.code && it.order == i + 1 }
            item {
                if (topic != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onOpen(topic) },
                        colors = CardDefaults.cardColors(containerColor = LCard)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "${i + 1}. $title",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val status = (if (done.contains(topic.id)) "Poora hua   " else "") +
                                (if (marks.contains(topic.id)) "Bookmarked" else "")
                            Text(
                                if (status.isBlank()) "Padhne ke liye tap karo" else status,
                                color = LAccent,
                                fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF121216))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("${i + 1}. $title", color = Color.Gray, fontSize = 16.sp)
                            Text("Jald aa raha hai", color = Color.DarkGray, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicScreen(
    topic: Topic,
    done: Boolean,
    marked: Boolean,
    progress: Progress,
    onToggleDone: () -> Unit,
    onToggleMark: () -> Unit,
    onSpeak: (String) -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit
) {
    var tab by remember(topic.id) { mutableStateOf(0) }
    val words = topic.sections.sumOf { it.body.split(Regex("\\s+")).size }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = {
                onStop()
                onBack()
            },
            colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = LBg)
        ) {
            Text("Wapas")
        }
        Text(topic.title, color = LAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Lagbhag $words shabd ka theory", color = Color.Gray, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onSpeak(fullText(topic)) },
                colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = LBg)
            ) {
                Text("Sunao")
            }
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = LCard, contentColor = Color.White)
            ) {
                Text("Ruko")
            }
            Button(
                onClick = onToggleDone,
                colors = ButtonDefaults.buttonColors(containerColor = LCard, contentColor = Color.White)
            ) {
                Text(if (done) "Poora hua" else "Poora karo")
            }
        }
        Button(
            onClick = onToggleMark,
            colors = ButtonDefaults.buttonColors(containerColor = LCard, contentColor = Color.White)
        ) {
            Text(if (marked) "Bookmarked (hatao)" else "Bookmark karo")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Padho", "Cards", "Quiz", "Practice").forEachIndexed { i, label ->
                Button(
                    onClick = { tab = i },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (tab == i) LAccent else LCard,
                        contentColor = if (tab == i) LBg else Color.White
                    )
                ) {
                    Text(label, fontSize = 13.sp)
                }
            }
        }
        when (tab) {
            0 -> ReadTab(topic)
            1 -> FlashTab(topic)
            2 -> QuizTab(topic, progress)
            else -> PracticeTab(topic, progress)
        }
    }
}

@Composable
private fun ReadTab(topic: Topic) {
    topic.sections.forEach { Section(it.heading, it.body) }
    if (topic.researchers.isNotEmpty()) {
        Section("Important researchers", topic.researchers.joinToString("\n\n"))
    }
    if (topic.books.isNotEmpty()) {
        Section("Recommended books aur further reading", topic.books.joinToString("\n\n"))
    }
    topic.cases.forEach { Section("Case study: ${it.title}", it.text) }
    if (topic.mindmap.isNotBlank()) {
        Section("Mind map", topic.mindmap)
    }
}

@Composable
private fun FlashTab(topic: Topic) {
    var i by remember(topic.id) { mutableStateOf(0) }
    var show by remember(topic.id) { mutableStateOf(false) }
    if (topic.flashcards.isEmpty()) {
        Text("Is topic ke flashcards abhi nahi hain.", color = Color.White)
        return
    }
    val f = topic.flashcards[i]
    Text("Card ${i + 1} / ${topic.flashcards.size}", color = LAccent, fontWeight = FontWeight.Bold)
    Section("Sawal", f.q)
    if (show) {
        Section("Jawab", f.a)
    }
    Button(
        onClick = { show = !show },
        colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = LBg)
    ) {
        Text(if (show) "Jawab chhupao" else "Jawab dikhao")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                if (i > 0) {
                    i--
                    show = false
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = LCard, contentColor = Color.White)
        ) {
            Text("Pichla card")
        }
        Button(
            onClick = {
                if (i < topic.flashcards.size - 1) {
                    i++
                    show = false
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = LCard, contentColor = Color.White)
        ) {
            Text("Agla card")
        }
    }
}

@Composable
private fun QuizTab(topic: Topic, progress: Progress) {
    var index by remember(topic.id) { mutableStateOf(0) }
    var score by remember(topic.id) { mutableStateOf(0) }
    var picked by remember(topic.id) { mutableStateOf<Int?>(null) }
    val qs = topic.mcqs
    if (qs.isEmpty()) {
        Text("Is topic ka quiz abhi nahi hai.", color = Color.White)
        return
    }
    if (index >= qs.size) {
        Text("Quiz khatam.", color = LAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Score: $score / ${qs.size}", color = Color.White, fontSize = 18.sp)
        Text("Ab tak ka best: ${progress.best(topic.id)}%", color = Color.Gray)
        Button(
            onClick = {
                index = 0
                score = 0
                picked = null
            },
            colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = LBg)
        ) {
            Text("Dobara khelo")
        }
        return
    }
    val q = qs[index]
    Text("Sawal ${index + 1} / ${qs.size}", color = LAccent, fontWeight = FontWeight.Bold)
    Section("Sawal", q.q)
    q.options.forEachIndexed { i, option ->
        val bg = when {
            picked == null -> LCard
            i == q.answer -> Color(0xFF1B5E20)
            i == picked -> Color(0xFF7F1D1D)
            else -> LCard
        }
        Card(
            modifier = Modifier.fillMaxWidth().clickable(enabled = picked == null) {
                picked = i
                if (i == q.answer) score++
            },
            colors = CardDefaults.cardColors(containerColor = bg)
        ) {
            Text(option, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(16.dp))
        }
    }
    if (picked != null) {
        val verdict = if (picked == q.answer) correctLines[index % correctLines.size] else wrongLines[index % wrongLines.size]
        Section("Johan", verdict + "\n\n" + q.explain)
        Button(
            onClick = {
                val finishing = index == qs.size - 1
                index++
                picked = null
                if (finishing) {
                    progress.saveBest(topic.id, score * 100 / qs.size)
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = LBg)
        ) {
            Text(if (index == qs.size - 1) "Result dekho" else "Agla sawal")
        }
    }
}

@Composable
private fun PracticeTab(topic: Topic, progress: Progress) {
    var note by remember(topic.id) { mutableStateOf(progress.note(topic.id)) }
    if (topic.shortQ.isNotEmpty()) {
        Section(
            "Short-answer questions",
            topic.shortQ.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n\n")
        )
    }
    if (topic.longQ.isNotEmpty()) {
        Section(
            "Long-answer questions",
            topic.longQ.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n\n")
        )
    }
    if (topic.thinkQ.isNotEmpty()) {
        Section(
            "Critical-thinking exercises",
            topic.thinkQ.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n\n")
        )
    }
    OutlinedTextField(
        value = note,
        onValueChange = {
            note = it
            progress.saveNote(topic.id, it)
        },
        label = { Text("Meri notes (sirf is phone par)") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
        colors = fieldColors()
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = LAccent,
    unfocusedBorderColor = Color(0xFF5A2A35),
    cursorColor = LAccent,
    focusedLabelColor = LAccent,
    unfocusedLabelColor = Color.Gray
)
