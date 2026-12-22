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

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) beginListening() else status = "Mic ki ijazat chahiye."
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            App(
                status = status,
                heard = heard,
                onSpeak = { speak(it) },
                onStop = { tts?.stop() },
                onMic = { startVoice() }
            )
        }
    }

    override fun onInit(state: Int) {
        if (state == TextToSpeech.SUCCESS) {
            val r = tts?.setLanguage(Locale("en", "IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
            ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(0.85f)
            tts?.setPitch(0.7f)
        }
    }

    private fun speak(text: String) {
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "johan")
        }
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
    onSpeak: (String) -> Unit,
    onStop: () -> Unit,
    onMic: () -> Unit
) {
    var selected by remember { mutableStateOf<Lesson?>(null) }
    var quizOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = selected != null || quizOpen) {
        onStop()
        selected = null
        quizOpen = false
    }
    Box(modifier = Modifier.fillMaxSize().background(Navy)) {
        val lesson = selected
        when {
            quizOpen -> QuizScreen(onBack = { quizOpen = false })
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
                onMic = onMic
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
    onMic: () -> Unit
) {
    var query by remember { mutableStateOf("") }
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
                Text("Bolo. Main sun raha hoon.", color = Color.White, fontSize = 15.sp)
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Aaj ka psychology fact", color = Cyan, fontWeight = FontWeight.Bold)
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
                val verdict = if (picked == q.answer) {
                    "Sahi. Par jawab se zyada zaroori hai ki tumne socha kaise."
                } else {
                    "Galat. Koi baat nahi. Galti mein bhi pattern dikhta hai."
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
