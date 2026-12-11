package com.khaled.kidsenglish

import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            MaterialTheme {
                FarmScreen(onSay = { word -> say(word) })
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(0.85f)
        }
    }

    private fun say(word: String) {
        if (ttsReady) {
            tts?.speak(word, TextToSpeech.QUEUE_FLUSH, null, "word")
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}

data class Animal(val emoji: String, val name: String)

private val Grass = Color(0xFFE6F4E2)
private val Leaf = Color(0xFF2F6B2F)
private val Barn = Color(0xFFB5523B)
private val Hay = Color(0xFFFFF3C9)
private val Soil = Color(0xFF5A3A2A)

@Composable
fun FarmScreen(onSay: (String) -> Unit) {
    val animals = remember {
        listOf(
            Animal("🐱", "Cat"),
            Animal("🐶", "Dog"),
            Animal("🐮", "Cow"),
            Animal("🐔", "Chicken")
        )
    }
    var found by remember { mutableStateOf(setOf<Int>()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Grass)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "مين مختبئ في المزرعة؟",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Leaf,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "اضغط على الباب لتعرف من خلفه",
            fontSize = 16.sp,
            color = Soil,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))

        for (row in 0 until 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (col in 0 until 2) {
                    val i = row * 2 + col
                    HidingDoor(animal = animals[i], revealed = i in found) {
                        found = found + i
                        onSay(animals[i].name)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "وجدت ${found.size} من ${animals.size}",
            fontSize = 18.sp,
            color = Leaf
        )
        if (found.size == animals.size) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = { found = emptySet() }) {
                Text("العب مرة ثانية")
            }
        }
    }
}

@Composable
fun HidingDoor(animal: Animal, revealed: Boolean, onTap: () -> Unit) {
    val scale by animateFloatAsState(
        targetValue = if (revealed) 1.08f else 1f,
        label = "pop"
    )
    Box(
        modifier = Modifier
            .size(140.dp)
            .scale(scale)
            .clip(RoundedCornerShape(28.dp))
            .background(if (revealed) Hay else Barn)
            .clickable(onClick = onTap),
        contentAlignment = Alignment.Center
    ) {
        if (revealed) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = animal.emoji, fontSize = 56.sp)
                Text(
                    text = animal.name,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Soil
                )
            }
        } else {
            Text(
                text = "?",
                fontSize = 56.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}
