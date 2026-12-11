package com.khaled.kidsenglish

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private lateinit var tracker: HeadTracker
    private var trackingOn by mutableStateOf(false)
    private var pose by mutableStateOf<HeadPose?>(null)
    private var trackerError by mutableStateOf<String?>(null)

    private val cameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startTracking()
        } else {
            trackerError = "لم يُسمح باستخدام الكاميرا. اللعب باللمس يعمل كالمعتاد."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        tracker = HeadTracker(
            activity = this,
            onPose = { p -> pose = p },
            onError = { msg ->
                trackerError = msg
                trackingOn = false
                pose = null
            }
        )
        setContent {
            MaterialTheme {
                FarmScreen(
                    onSay = { word -> say(word) },
                    trackingOn = trackingOn,
                    pose = pose,
                    error = trackerError,
                    onToggleTracking = { toggleTracking() }
                )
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

    private fun toggleTracking() {
        if (trackingOn) {
            tracker.stop()
            trackingOn = false
            pose = null
        } else if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startTracking()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startTracking() {
        trackerError = null
        trackingOn = true
        tracker.start()
    }

    override fun onDestroy() {
        tracker.release()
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
fun FarmScreen(
    onSay: (String) -> Unit,
    trackingOn: Boolean,
    pose: HeadPose?,
    error: String?,
    onToggleTracking: () -> Unit
) {
    val animals = remember {
        listOf(
            Animal("🐱", "Cat"),
            Animal("🐶", "Dog"),
            Animal("🐮", "Cow"),
            Animal("🐔", "Chicken")
        )
    }
    var found by remember { mutableStateOf(setOf<Int>()) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Grass)
    ) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()

        Column(
            modifier = Modifier
                .fillMaxSize()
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
            Spacer(Modifier.height(24.dp))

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

            Text(
                text = "وجدت ${found.size} من ${animals.size}",
                fontSize = 18.sp,
                color = Leaf
            )
            if (found.size == animals.size) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = { found = emptySet() }) {
                    Text("العب مرة ثانية")
                }
            }

            Spacer(Modifier.height(20.dp))
            Button(onClick = onToggleTracking) {
                Text(if (trackingOn) "إيقاف تتبع الرأس" else "تشغيل تتبع الرأس")
            }
            Spacer(Modifier.height(8.dp))
            val status = when {
                error != null -> error
                !trackingOn -> "الكاميرا لا تعمل إلا عند التشغيل، ولا تُحفظ أي صورة"
                pose == null -> "أبحث عن وجهك… انظر إلى الشاشة"
                else -> "تتبع الرأس يعمل ✅   القرب: ${(pose.eyeDistance * 100).roundToInt()}"
            }
            Text(
                text = status,
                fontSize = 14.sp,
                color = Soil,
                textAlign = TextAlign.Center
            )
        }

        if (trackingOn && pose != null) {
            val dotX by animateFloatAsState(
                targetValue = pose.x * screenW,
                animationSpec = tween(80),
                label = "dotX"
            )
            val dotY by animateFloatAsState(
                targetValue = pose.y * screenH,
                animationSpec = tween(80),
                label = "dotY"
            )
            val radius = with(LocalDensity.current) { 14.dp.toPx() }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (dotX - radius).roundToInt(),
                            (dotY - radius).roundToInt()
                        )
                    }
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC2F6B2F))
                    .border(3.dp, Color.White, CircleShape)
            )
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
