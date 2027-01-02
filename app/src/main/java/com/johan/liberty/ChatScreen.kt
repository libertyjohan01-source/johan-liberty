package com.johan.liberty

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

typealias DoneHook = (() -> Unit)?

private const val CHAT_FILE = "chat.enc"
private const val KEY_FILE = "api.enc"

private val CBg = Color(0xFF0B0B0F)
private val CCard = Color(0xFF1C0E14)
private val CUser = Color(0xFF3A1320)
private val CAccent = Color(0xFFFF2E4D)

// ---------- chat ka dimaag: message, online/offline ka faisla, history ----------

class ChatController(
    private val activityContext: Context,
    private val appContext: Context
) {
    val messages = mutableStateListOf<ChatMessage>()
    var debate by mutableStateOf(false)
    var thinking by mutableStateOf(false)
    var online by mutableStateOf(false)
    var hasKey by mutableStateOf(false)
    var notice by mutableStateOf("")
    var model by mutableStateOf(AiClient.DEFAULT_MODEL)

    private val main = Handler(Looper.getMainLooper())
    private val brain = OfflineBrain(appContext)
    private val prefs = appContext.getSharedPreferences("doom_chat", Context.MODE_PRIVATE)

    init {
        model = prefs.getString("model", AiClient.DEFAULT_MODEL) ?: AiClient.DEFAULT_MODEL
    }

    fun refreshStatus() {
        online = isOnline(appContext)
        hasKey = SecureStore.exists(appContext, KEY_FILE)
    }

    fun load() {
        refreshStatus()
        val s = SecureStore.read(appContext, CHAT_FILE) ?: return
        try {
            val arr = JSONArray(s)
            messages.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                messages.add(ChatMessage(o.optString("r"), o.optString("t"), o.optString("s")))
            }
        } catch (e: Exception) {
            // kharab file ko chhod do
        }
    }

    private fun save() {
        val arr = JSONArray()
        for (m in messages.takeLast(60)) {
            arr.put(JSONObject().put("r", m.role).put("t", m.text).put("s", m.source))
        }
        SecureStore.write(appContext, CHAT_FILE, arr.toString())
    }

    private fun add(role: String, text: String, source: String = "") {
        messages.add(ChatMessage(role, text, source))
        while (messages.size > 60) messages.removeAt(0)
        save()
    }

    fun clear() {
        messages.clear()
        SecureStore.delete(appContext, CHAT_FILE)
        notice = "Chat saaf ho gayi."
    }

    fun saveKey(raw: String): String {
        val k = raw.trim()
        if (k.length < 20) return "Ye API key jaisi nahi lagti. Poori key paste karo."
        return if (SecureStore.write(appContext, KEY_FILE, k)) {
            hasKey = true
            "API key phone par encrypted save ho gayi."
        } else {
            "Key save nahi ho paayi."
        }
    }

    fun removeKey() {
        SecureStore.delete(appContext, KEY_FILE)
        hasKey = false
    }

    fun saveModel(raw: String) {
        val m = raw.trim().ifEmpty { AiClient.DEFAULT_MODEL }
        model = m
        prefs.edit().putString("model", m).apply()
    }

    private fun buildTurns(): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        for (m in messages.takeLast(12)) {
            val role = if (m.role == "user") "user" else "assistant"
            if (out.isNotEmpty() && out.last().first == role) {
                val prev = out.removeAt(out.size - 1)
                out.add(Pair(role, prev.second + "\n\n" + m.text))
            } else {
                out.add(Pair(role, m.text))
            }
        }
        while (out.isNotEmpty() && out.first().first != "user") out.removeAt(0)
        return out
    }

    fun send(text: String, spoken: Boolean, onReply: (String) -> Unit) {
        val q = text.trim()
        if (q.isEmpty() || thinking) return
        notice = ""
        val last = messages.lastOrNull()
        val awaiting = last != null && last.role == "assistant" && last.text.endsWith("Haan ya nahi bolo.")
        add("user", q)
        refreshStatus()

        // Phone ke command pehle jaise chalenge (call, WhatsApp, torch, alarm, music...)
        if (awaiting || looksLikeDeviceCommand(q)) {
            val reply = try {
                handleCommand(activityContext, q)
            } catch (e: Exception) {
                "Command chalane mein dikkat aayi."
            }
            add("assistant", reply, "Phone command")
            onReply(reply)
            return
        }

        val useOnline = hasKey && online
        val turns = buildTurns()
        val debateNow = debate
        val modelNow = model
        thinking = true
        Thread {
            var source = "Offline"
            var reply = ""
            try {
                if (useOnline) {
                    val key = SecureStore.read(appContext, KEY_FILE)
                    val res = if (key == null) {
                        AiClient.Result(null, "API key padhi nahi ja saki. Settings mein dobara save karo.")
                    } else {
                        AiClient.ask(
                            key, modelNow, AiPrompts.system(debateNow, spoken), turns,
                            if (spoken) 400 else 900
                        )
                    }
                    val t = res.text
                    if (t != null) {
                        reply = t
                        source = "Online AI"
                    } else {
                        reply = "Online jawab nahi mila: ${res.error}\n\nOffline jawab:\n" +
                            brain.answer(q, debateNow)
                    }
                } else {
                    reply = brain.answer(q, debateNow)
                }
            } catch (e: Exception) {
                reply = "Kuch gadbad ho gayi. Dobara try karo."
            }
            main.post {
                add("assistant", reply, source)
                thinking = false
                onReply(reply)
            }
        }.start()
    }
}

// ---------- chat ki screen ----------

@Composable
fun ChatScreen(
    speaking: Boolean,
    listening: Boolean,
    onSpeak: (String) -> Unit,
    onStopSpeak: () -> Unit,
    onVoiceInput: ((String) -> Unit) -> Unit,
    setDoneHook: (DoneHook) -> Unit,
    onExit: () -> Unit
) {
    val ctx = LocalContext.current
    val ctrl = remember { ChatController(ctx, ctx.applicationContext).also { it.load() } }
    var input by remember { mutableStateOf("") }
    var speakReplies by remember { mutableStateOf(true) }
    var autoListen by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun sendText(t: String, spoken: Boolean) {
        ctrl.send(t, spoken) { reply ->
            if (spoken || speakReplies) onSpeak(speakable(reply))
        }
    }

    fun startVoice() {
        onStopSpeak()
        onVoiceInput { heard ->
            if (heard.isBlank()) {
                ctrl.notice = "Sunai nahi diya. Dobara mic dabao ya type karo."
            } else {
                sendText(heard, true)
            }
        }
    }

    DisposableEffect(autoListen) {
        if (autoListen) {
            setDoneHook { if (!ctrl.thinking) startVoice() }
        } else {
            setDoneHook(null)
        }
        onDispose { setDoneHook(null) }
    }

    val itemCount = ctrl.messages.size +
        (if (ctrl.thinking) 1 else 0) +
        (if (ctrl.messages.isEmpty()) 1 else 0)
    if (!showSettings) {
        LaunchedEffect(itemCount) {
            if (itemCount > 0) listState.animateScrollToItem(itemCount - 1)
        }
    }

    BackHandler(enabled = true) {
        onStopSpeak()
        if (showSettings) {
            showSettings = false
            ctrl.refreshStatus()
        } else {
            onExit()
        }
    }

    val statusLine = when {
        ctrl.online && ctrl.hasKey -> "Online AI chalu"
        ctrl.online && !ctrl.hasKey -> "Internet hai, par API key nahi. Offline mode"
        else -> "Offline mode (internet nahi)"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CBg)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    onStopSpeak()
                    onExit()
                },
                colors = ButtonDefaults.buttonColors(containerColor = CAccent, contentColor = CBg)
            ) {
                Text("Wapas")
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text("Doom Chat", color = CAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(statusLine, color = Color.White, fontSize = 12.sp)
            }
        }
        Spacer(modifier = Modifier.padding(4.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Toggle("Debate mode", ctrl.debate, { ctrl.debate = it }, Modifier.weight(1f))
            Toggle("Awaaz mein jawab", speakReplies, { speakReplies = it }, Modifier.weight(1f))
            Toggle("Auto sunna", autoListen, { autoListen = it }, Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    showSettings = !showSettings
                    ctrl.refreshStatus()
                },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CCard, contentColor = Color.White)
            ) {
                Text(if (showSettings) "Chat par wapas" else "Settings (API key)", fontSize = 13.sp)
            }
            Button(
                onClick = { confirmClear = true },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CCard, contentColor = Color.White)
            ) {
                Text("Chat saaf karo", fontSize = 13.sp)
            }
        }
        Spacer(modifier = Modifier.padding(4.dp))

        if (showSettings) {
            SettingsPanel(ctrl, Modifier.weight(1f))
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (ctrl.messages.isEmpty()) {
                    item {
                        Text(
                            "Namaste, main Doom hoon. Kuch bhi poochho, type karke ya Mic dabakar. " +
                                "Debate mode mein apna tark daalo, main uski jaanch karunga. " +
                                "Online mode (internet + API key) mein meri samajh poori hoti hai. " +
                                "Offline mein main sirf Psychology Academy ke topics aur tayyar baatein jaanta hoon.",
                            color = Color.White,
                            fontSize = 14.sp,
                            lineHeight = 21.sp
                        )
                    }
                }
                items(ctrl.messages) { m -> Bubble(m) }
                if (ctrl.thinking) {
                    item { Text("Soch raha hoon...", color = CAccent, fontSize = 14.sp) }
                }
            }
        }

        val indicator = when {
            listening -> "Sun raha hoon... ab bolo"
            speaking -> "Bol raha hoon..."
            ctrl.thinking -> "Soch raha hoon..."
            else -> ctrl.notice
        }
        if (indicator.isNotEmpty()) {
            Text(indicator, color = CAccent, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
        }
        if (speaking) {
            Button(
                onClick = onStopSpeak,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CAccent, contentColor = CBg)
            ) {
                Text("Ruko (beech mein roko)")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                label = { Text("Kuch poochho...") },
                maxLines = 3,
                colors = chatFieldColors()
            )
            Spacer(modifier = Modifier.width(6.dp))
            Button(
                onClick = { startVoice() },
                contentPadding = PaddingValues(horizontal = 10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CCard, contentColor = Color.White)
            ) {
                Text(if (listening) "..." else "Mic")
            }
            Spacer(modifier = Modifier.width(6.dp))
            Button(
                onClick = {
                    val t = input
                    input = ""
                    sendText(t, false)
                },
                contentPadding = PaddingValues(horizontal = 10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CAccent, contentColor = CBg)
            ) {
                Text("Bhejo")
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Chat saaf karein?") },
            text = { Text("Poori chat history is phone se hamesha ke liye hat jayegi.") },
            confirmButton = {
                Button(onClick = {
                    ctrl.clear()
                    confirmClear = false
                }) {
                    Text("Haan, saaf karo")
                }
            },
            dismissButton = {
                Button(onClick = { confirmClear = false }) {
                    Text("Nahi")
                }
            }
        )
    }
}

@Composable
private fun Toggle(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.White, fontSize = 11.sp)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = CAccent
            )
        )
    }
}

@Composable
private fun Bubble(m: ChatMessage) {
    val mine = m.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.9f),
            colors = CardDefaults.cardColors(containerColor = if (mine) CUser else CCard)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(m.text, color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
                if (!mine && m.source.isNotEmpty()) {
                    Text(m.source, color = CAccent, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsPanel(ctrl: ChatController, modifier: Modifier) {
    var keyInput by remember { mutableStateOf("") }
    var modelInput by remember { mutableStateOf(ctrl.model) }
    var msg by remember { mutableStateOf("") }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Online AI ki settings", color = CAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
            "API key sirf is phone par, encrypted roop mein save hoti hai. Ise kabhi GitHub, code, " +
                "screenshot ya kisi ko mat bhejna. Key Anthropic ke developer console (platform.claude.com) " +
                "se banti hai, aur is par aapke account se paisa kat sakta hai. " +
                "Bina key ke Doom offline mode mein chalta hai.",
            color = Color.White,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Text(
            if (ctrl.hasKey) "Abhi: API key save hai." else "Abhi: API key nahi hai.",
            color = CAccent,
            fontSize = 14.sp
        )
        OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("API key yahan paste karo") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            colors = chatFieldColors()
        )
        Button(
            onClick = {
                msg = ctrl.saveKey(keyInput)
                keyInput = ""
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CAccent, contentColor = CBg)
        ) {
            Text("Key save karo")
        }
        Button(
            onClick = {
                ctrl.removeKey()
                msg = "API key hata di gayi."
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CCard, contentColor = Color.White)
        ) {
            Text("Key hatao")
        }
        OutlinedTextField(
            value = modelInput,
            onValueChange = { modelInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Model ka naam") },
            singleLine = true,
            colors = chatFieldColors()
        )
        Button(
            onClick = {
                ctrl.saveModel(modelInput)
                msg = "Model save ho gaya: " + ctrl.model
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CCard, contentColor = Color.White)
        ) {
            Text("Model save karo")
        }
        if (msg.isNotEmpty()) {
            Text(msg, color = Color.White, fontSize = 14.sp)
        }
    }
}

@Composable
private fun chatFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = CAccent,
    unfocusedBorderColor = Color(0xFF5A2A35),
    cursorColor = CAccent,
    focusedLabelColor = CAccent,
    unfocusedLabelColor = Color.Gray
)
