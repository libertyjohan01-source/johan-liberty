package com.johan.liberty

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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

private val Navy = Color(0xFF0B0B0F)
private val CardBg = Color(0xFF1C0E14)
private val Cyan = Color(0xFFFF2E4D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    var selected by remember { mutableStateOf<Lesson?>(null) }
    BackHandler(enabled = selected != null) { selected = null }
    Box(modifier = Modifier.fillMaxSize().background(Navy)) {
        val lesson = selected
        if (lesson == null) {
            HomeScreen(onOpen = { selected = it })
        } else {
            LessonScreen(lesson = lesson, onBack = { selected = null })
        }
    }
}

@Composable
fun HomeScreen(onOpen: (Lesson) -> Unit) {
    val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
    val fact = facts[day % facts.size]
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("JOHAN LIBERTY", color = Cyan, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("Haan, bolo, main sun raha hoon. Aaj kya seekhna hai?", color = Color.White, fontSize = 15.sp)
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
            Text("Cognitive Biases", color = Cyan, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        items(lessons) { lesson ->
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
fun LessonScreen(lesson: Lesson, onBack: () -> Unit) {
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
        Section("Ye kya hai?", lesson.summary)
        Section("Real-life example", lesson.example)
        Section("Aap kya kar sakte ho", lesson.tip)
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
