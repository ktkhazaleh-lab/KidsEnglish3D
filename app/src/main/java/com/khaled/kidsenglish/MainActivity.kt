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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private lateinit var tracker: HeadTracker
    private var trackingOn by mutableStateOf(false)
    private var pose by mutableStateOf<HeadPose?>(null)
    private var neutral by mutableStateOf<Pair<Float, Float>?>(null)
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
            onPose = { p ->
                pose = p
                if (p != null && neutral == null) {
                    neutral = Pair(p.x, p.y)
                }
            },
            onError = { msg ->
                trackerError = msg
                trackingOn = false
                pose = null
                neutral = null
            }
        )
        setContent {
            MaterialTheme {
                GameScreen(
                    onSay = { word -> say(word) },
                    trackingOn = trackingOn,
                    pose = pose,
                    neutral = neutral,
                    error = trackerError,
                    onToggleTracking = { toggleTracking() },
                    onRecenter = { neutral = pose?.let { Pair(it.x, it.y) } }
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

    private fun say(text: String) {
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "word")
        }
    }

    private fun toggleTracking() {
        if (trackingOn) {
            tracker.stop()
            trackingOn = false
            pose = null
            neutral = null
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
        neutral = null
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

data class Animal(val emoji: String, val name: String, val arabic: String)
data class Round(val animal: Animal, val hider: String)

private val Sky = Color(0xFFCDEBFA)
private val Hill = Color(0xFF9ED58B)
private val Page = Color(0xFFE6F4E2)
private val Leaf = Color(0xFF2F6B2F)
private val Soil = Color(0xFF5A3A2A)

private const val PEEK_DP = 120f
private const val CENTER_DP = 60f

@Composable
fun GameScreen(
    onSay: (String) -> Unit,
    trackingOn: Boolean,
    pose: HeadPose?,
    neutral: Pair<Float, Float>?,
    error: String?,
    onToggleTracking: () -> Unit,
    onRecenter: () -> Unit
) {
    val rounds = remember {
        listOf(
            Round(Animal("🐱", "Cat", "القط"), "🌳"),
            Round(Animal("🐶", "Dog", "الكلب"), "🏠"),
            Round(Animal("🐮", "Cow", "البقرة"), "🌲")
        )
    }
    var roundIndex by remember { mutableStateOf(0) }
    var found by remember(roundIndex) { mutableStateOf(false) }
    var armed by remember(roundIndex) { mutableStateOf(false) }
    var amp by remember { mutableStateOf(800f) }
    val round = rounds[roundIndex]

    val rawX = if (pose != null && neutral != null) pose.x - neutral.first else 0f
    val rawY = if (pose != null && neutral != null) pose.y - neutral.second else 0f
    val hx = rawX.coerceIn(-0.35f, 0.35f)
    val hy = rawY.coerceIn(-0.35f, 0.35f)

    val nearCenter = abs(hx) * amp < CENTER_DP
    val peeking = trackingOn && armed && !found && abs(hx) * amp >= PEEK_DP

    LaunchedEffect(nearCenter, roundIndex) {
        if (nearCenter) armed = true
    }
    LaunchedEffect(peeking, roundIndex) {
        if (peeking) {
            delay(350)
            found = true
            onSay(round.animal.name)
        }
    }
    LaunchedEffect(roundIndex) {
        delay(700)
        onSay("Find the ${round.animal.name}")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Page)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Find the ${round.animal.name}!",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Leaf
        )
        Text(
            text = "ابحث عن ${round.animal.arabic}",
            fontSize = 16.sp,
            color = Soil
        )
        Spacer(Modifier.height(16.dp))

        DepthScene(
            round = round,
            hx = hx,
            hy = hy,
            amp = amp,
            found = found,
            onTap = {
                found = true
                onSay(round.animal.name)
            }
        )

        Spacer(Modifier.height(12.dp))
        if (found) {
            Text(
                text = "${round.animal.name}  •  ${round.animal.arabic}",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Leaf
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { roundIndex = (roundIndex + 1) % rounds.size }) {
                Text(if (roundIndex == rounds.size - 1) "العب من جديد" else "التالي")
            }
        } else {
            Text(
                text = if (trackingOn) "حرّك رأسك يمينًا أو يسارًا لتنظر خلف الشيء"
                else "اضغط على المشهد، أو شغّل تتبع الرأس",
                fontSize = 15.sp,
                color = Soil,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onToggleTracking) {
                Text(if (trackingOn) "إيقاف تتبع الرأس" else "تشغيل تتبع الرأس")
            }
            if (trackingOn) {
                Button(onClick = onRecenter) { Text("ضبط الوسط") }
            }
        }

        if (trackingOn) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "الحساسية: ${amp.roundToInt()}",
                fontSize = 14.sp,
                color = Soil
            )
            Slider(
                value = amp,
                onValueChange = { amp = it },
                valueRange = 400f..1600f
            )
        }

        Spacer(Modifier.height(4.dp))
        val status = when {
            error != null -> error
            !trackingOn -> "الكاميرا لا تعمل إلا عند التشغيل، ولا تُحفظ أي صورة"
            pose == null -> "أبحث عن وجهك… انظر إلى الشاشة"
            else -> "الانحراف: ${(hx * 100).roundToInt()}   القرب: ${(pose.eyeDistance * 100).roundToInt()}"
        }
        Text(
            text = status,
            fontSize = 13.sp,
            color = Soil,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun DepthScene(
    round: Round,
    hx: Float,
    hy: Float,
    amp: Float,
    found: Boolean,
    onTap: () -> Unit
) {
    val hiderX by animateFloatAsState(-hx * amp * 0.7f, tween(60), label = "hiderX")
    val hiderY by animateFloatAsState(-hy * amp * 0.25f, tween(60), label = "hiderY")
    val animalX by animateFloatAsState(hx * amp * 0.3f, tween(60), label = "animalX")
    val farX by animateFloatAsState(hx * amp * 0.8f, tween(60), label = "farX")
    val slide by animateFloatAsState(if (found) 160f else 0f, tween(400), label = "slide")
    val pop by animateFloatAsState(if (found) 1.35f else 1f, label = "pop")
    val slideDir = remember(found) { if (hx >= 0f) -1f else 1f }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Sky)
            .clickable(enabled = !found, onClick = onTap)
    ) {
        // Far layer: sun and hill
        Text(
            text = "☀️",
            fontSize = 48.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 16.dp, end = 24.dp)
                .offset(x = farX.dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .requiredWidth(1000.dp)
                .height(150.dp)
                .offset(x = farX.dp)
                .clip(RoundedCornerShape(topStart = 500.dp, topEnd = 500.dp))
                .background(Hill)
        )

        // Middle layer: the hidden animal
        Text(
            text = round.animal.emoji,
            fontSize = 72.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = animalX.dp, y = 40.dp)
                .scale(pop)
        )

        // Near layer: the thing it hides behind
        Text(
            text = round.hider,
            fontSize = 170.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = (hiderX + slideDir * slide).dp, y = (hiderY + 10f).dp)
        )
    }
}
