package com.johan.liberty

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.Locale

private val Navy = Color(0xFF0B0B0F)
private val CardBg = Color(0xFF1C0E14)
private val Cyan = Color(0xFFFF2E4D)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var status by mutableStateOf("Mic dabao aur bolo.")
    private var heard by mutableStateOf("")
    private var pitch by mutableStateOf(0.7f)
    private var rate by mutableStateOf(0.85f)
    private var voiceLabel by mutableStateOf("Default awaaz")
    private var voiceIndex = -1

    private val prefs by lazy { getSharedPreferences("johan", MODE_PRIVATE) }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) beginListening() else status = "Mic ki ijazat chahiye."
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pitch = prefs.getFloat("pitch", 0.7f)
        rate = prefs.getFloat("rate", 0.85f)
        tts = TextToSpeech(this, this)
        setContent {
            App(
                status = status,
                heard = heard,
                pitch = pitch,
                rate = rate,
                voiceLabel = voiceLabel,
                onSpeak = { speak(it) },
                onStop = { tts?.stop() },
                onMic = { startVoice() },
                onPitch = { setPitchValue(it) },
                onRate = { setRateValue(it) },
                onNextVoice = { nextVoice() }
            )
        }
    }

    override fun onInit(state: Int) {
        if (state == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val r = engine.setLanguage(Locale("en", "IN"))
            ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            val saved = prefs.getString("voice", null)
            if (saved != null) {
                val v = engine.voices?.firstOrNull { it.name == saved }
                if (v != null) {
                    engine.setVoice(v)
                    voiceLabel = v.name
                }
            }
            engine.setSpeechRate(rate)
            engine.setPitch(pitch)
        }
    }

    // Lambi text ko tukdon mein bolta hai, kyunki TTS ek baar mein lagbhag 4000 akshar hi leta hai.
    private fun speak(text: String) {
        if (!ttsReady) return
        val parts = chunk(text)
        parts.forEachIndexed { i, p ->
            val mode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(p, mode, null, "johan$i")
        }
    }

    private fun chunk(text: String, max: Int = 3500): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        fun flush() {
            if (cur.isNotEmpty()) {
                out.add(cur.toString())
                cur.setLength(0)
            }
        }
        for (line in text.split("\n")) {
            val p = line.trim()
            if (p.isEmpty()) continue
            if (cur.length + p.length + 1 > max) flush()
            if (p.length > max) {
                for (s in p.split(". ")) {
                    if (cur.length + s.length + 2 > max) flush()
                    cur.append(s.take(max)).append(". ")
                }
            } else {
                cur.append(p).append("\n")
            }
        }
        flush()
        return out
    }

    private fun setPitchValue(v: Float) {
        pitch = v
        tts?.setPitch(v)
        prefs.edit().putFloat("pitch", v).apply()
    }

    private fun setRateValue(v: Float) {
        rate = v
        tts?.setSpeechRate(v)
        prefs.edit().putFloat("rate", v).apply()
    }

    private fun nextVoice() {
        val engine = tts ?: return
        val list = engine.voices
            ?.filter {
                (it.locale.language == "en" || it.locale.language == "hi") &&
                    !it.isNetworkConnectionRequired
            }
            ?.sortedBy { it.name }
            ?: emptyList()
        if (list.isEmpty()) {
            voiceLabel = "Koi alag awaaz nahi mili."
            return
        }
        voiceIndex = (voiceIndex + 1) % list.size
        val v = list[voiceIndex]
        engine.setVoice(v)
        voiceLabel = "Awaaz ${voiceIndex + 1} / ${list.size}  (${v.name})"
        prefs.edit().putString("voice", v.name).apply()
        speak("Bolo. Main sun raha hoon.")
    }

    private fun startVoice() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            beginListening()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun beginListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status = "Is phone par speech recognition nahi mila."
            return
        }
        tts?.stop()
        recognizer?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                status = "Bolo. Main sun raha hoon."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                status = "Samajh raha hoon..."
            }
            override fun onError(error: Int) {
                status = "Sunai nahi diya. Dobara try karo. (code $error)"
            }
            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (text == null) {
                    status = "Kuch samajh nahi aaya."
                    return
                }
                heard = text
                val reply = handleCommand(this@MainActivity, text)
                status = reply
                speak(reply)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        r.startListening(intent)
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
fun App(
    status: String,
    heard: String,
    pitch: Float,
    rate: Float,
    voiceLabel: String,
    onSpeak: (String) -> Unit,
    onStop: () -> Unit,
    onMic: () -> Unit,
    onPitch: (Float) -> Unit,
    onRate: (Float) -> Unit,
    onNextVoice: () -> Unit
) {
    var selected by remember { mutableStateOf<Lesson?>(null) }
    var quizOpen by remember { mutableStateOf(false) }
    var voiceOpen by remember { mutableStateOf(false) }
    var libraryOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = !libraryOpen && (selected != null || quizOpen || voiceOpen)) {
        onStop()
        selected = null
        quizOpen = false
        voiceOpen = false
    }
    Box(modifier = Modifier.fillMaxSize().background(Navy)) {
        val lesson = selected
        when {
            libraryOpen -> LibraryScreen(
                onSpeak = onSpeak,
                onStop = onStop,
                onExit = { libraryOpen = false }
            )
            quizOpen -> QuizScreen(onBack = { quizOpen = false })
            voiceOpen -> VoiceSettingsScreen(
                pitch = pitch,
                rate = rate,
                voiceLabel = voiceLabel,
                onPitch = onPitch,
                onRate = onRate,
                onNextVoice = onNextVoice,
                onTest = { onSpeak("Main sun raha hoon. Bolo, kya jaanna hai?") },
                onBack = {
                    onStop()
                    voiceOpen = false
                }
            )
            lesson != null -> LessonScreen(
                lesson = lesson,
                onSpeak = onSpeak,
                onStop = onStop,
                onBack = {
                    onStop()
                    selected = null
                }
            )
            else -> HomeScreen(
                status = status,
                heard = heard,
                onOpen = { selected = it },
                onQuiz = { quizOpen = true },
                onMic = onMic,
                onVoice = { voiceOpen = true },
                onLibrary = { libraryOpen = true }
            )
        }
    }
}

@Composable
fun HomeScreen(
    status: String,
    heard: String,
    onOpen: (Lesson) -> Unit,
    onQuiz: () -> Unit,
    onMic: () -> Unit,
    onVoice: () -> Unit,
    onLibrary: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val greeting = remember { greetings.random() }
    val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
    val fact = facts[day % facts.size]
    val shown = lessons.filter {
        query.isBlank() ||
            it.title.contains(query, ignoreCase = true) ||
            it.summary.contains(query, ignoreCase = true)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("JOHAN LIBERTY", color = Cyan, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(greeting, color = Color.White, fontSize = 15.sp)
            }
        }
        item {
            Button(
                onClick = onMic,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
            ) {
                Text("Johan se bolo (mic)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (heard.isNotEmpty()) {
                        Text("Suna: $heard", color = Color.Gray, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Text(status, color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Try: open WhatsApp, play music, next, volume up, time, explain halo effect",
                        color = Cyan,
                        fontSize = 13.sp
                    )
                }
            }
        }
        item {
            Button(
                onClick = onLibrary,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
            ) {
                Text("Psychology Academy", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Aaj ka observation", color = Cyan, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(fact, color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
                }
            }
        }
        item {
            Button(
                onClick = onQuiz,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
            ) {
                Text("Quiz khelo", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        item {
            Button(
                onClick = onVoice,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CardBg, contentColor = Color.White)
            ) {
                Text("Awaaz settings", fontSize = 16.sp)
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Topic dhoondho") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Cyan,
                    unfocusedBorderColor = Color(0xFF5A2A35),
                    cursorColor = Cyan,
                    focusedLabelColor = Cyan,
                    unfocusedLabelColor = Color.Gray
                )
            )
        }
        item {
            Text("Cognitive Biases", color = Cyan, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        if (shown.isEmpty()) {
            item {
                Text("Kuch nahi mila. Doosra shabd try karo.", color = Color.White)
            }
        }
        items(shown) { lesson ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(lesson) },
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(lesson.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(lesson.category, color = Cyan, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun VoiceSettingsScreen(
    pitch: Float,
    rate: Float,
    voiceLabel: String,
    onPitch: (Float) -> Unit,
    onRate: (Float) -> Unit,
    onNextVoice: () -> Unit,
    onTest: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = onBack,
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
        ) {
            Text("Wapas")
        }
        Text("Johan ki awaaz", color = Cyan, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Section("Gehrai (pitch)", "Kam matlab zyada gehri awaaz. Abhi: ${"%.2f".format(pitch)}")
        Slider(
            value = pitch,
            onValueChange = onPitch,
            valueRange = 0.4f..1.2f,
            colors = SliderDefaults.colors(
                thumbColor = Cyan,
                activeTrackColor = Cyan,
                inactiveTrackColor = CardBg
            )
        )
        Section("Raftaar (speed)", "Kam matlab dheemi awaaz. Abhi: ${"%.2f".format(rate)}")
        Slider(
            value = rate,
            onValueChange = onRate,
            valueRange = 0.5f..1.2f,
            colors = SliderDefaults.colors(
                thumbColor = Cyan,
                activeTrackColor = Cyan,
                inactiveTrackColor = CardBg
            )
        )
        Section("Awaaz ka type", voiceLabel)
        Button(
            onClick = onNextVoice,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
        ) {
            Text("Agli awaaz try karo")
        }
        Button(
            onClick = onTest,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CardBg, contentColor = Color.White)
        ) {
            Text("Test: Johan bolo")
        }
    }
}

@Composable
fun LessonScreen(
    lesson: Lesson,
    onSpeak: (String) -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = onBack,
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
        ) {
            Text("Wapas")
        }
        Text(lesson.title, color = Cyan, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    onSpeak("${lesson.title}. ${lesson.summary} Example. ${lesson.example} ${lesson.tip}")
                },
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
            ) {
                Text("Sunao")
            }
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = CardBg, contentColor = Color.White)
            ) {
                Text("Ruko")
            }
        }
        Section("Ye kya hai?", lesson.summary)
        Section("Real-life example", lesson.example)
        Section("Aap kya kar sakte ho", lesson.tip)
    }
}

@Composable
fun QuizScreen(onBack: () -> Unit) {
    var index by remember { mutableStateOf(0) }
    var score by remember { mutableStateOf(0) }
    var picked by remember { mutableStateOf<Int?>(null) }
    val finished = index >= questions.size
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = onBack,
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
        ) {
            Text("Wapas")
        }
        if (finished) {
            Text("Quiz khatam.", color = Cyan, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Aapka score: $score / ${questions.size}", color = Color.White, fontSize = 20.sp)
            Button(
                onClick = {
                    index = 0
                    score = 0
                    picked = null
                },
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
            ) {
                Text("Dobara khelo")
            }
        } else {
            val q = questions[index]
            Text("Sawal ${index + 1} / ${questions.size}", color = Cyan, fontWeight = FontWeight.Bold)
            Section("Sawal", q.text)
            q.options.forEachIndexed { i, option ->
                val bg = when {
                    picked == null -> CardBg
                    i == q.answer -> Color(0xFF1B5E20)
                    i == picked -> Color(0xFF7F1D1D)
                    else -> CardBg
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
                val verdict = remember(index, picked) {
                    if (picked == q.answer) correctLines.random() else wrongLines.random()
                }
                Section("Johan", verdict + "\n\n" + q.explain)
                Button(
                    onClick = {
                        index++
                        picked = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)
                ) {
                    Text(if (index == questions.size - 1) "Result dekho" else "Agla sawal")
                }
            }
        }
    }
}

@Composable
fun Section(heading: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(heading, color = Cyan, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(body, color = Color.White, fontSize = 16.sp, lineHeight = 24.sp)
        }
    }
}
