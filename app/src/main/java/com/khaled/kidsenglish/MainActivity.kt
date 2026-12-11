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
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.mutableStateListOf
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
import kotlin.random.Random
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

// ---------- Game data ----------

data class Animal(val emoji: String, val name: String, val arabic: String)

/** One hiding place: an animal sits behind a hider at a given depth. */
data class Slot(
    val animal: Animal,
    val hider: String,
    val x: Float,       // horizontal position on the scene (dp from center)
    val offset: Float,  // how far the animal sits to the side of the hider (dp)
    val depth: Float    // 0.5 = far, 1.0 = very near
)

data class RoundData(val slots: List<Slot>, val target: Int)

private val ANIMALS = listOf(
    Animal("🐱", "Cat", "القط"),
    Animal("🐶", "Dog", "الكلب"),
    Animal("🐮", "Cow", "البقرة"),
    Animal("🐔", "Chicken", "الدجاجة"),
    Animal("🐷", "Pig", "الخنزير"),
    Animal("🐴", "Horse", "الحصان"),
    Animal("🐑", "Sheep", "الخروف"),
    Animal("🦆", "Duck", "البطة"),
    Animal("🐰", "Rabbit", "الأرنب"),
    Animal("🐸", "Frog", "الضفدع")
)

private val HIDERS = listOf("🌳", "🏠", "🌲", "🌴", "⛺")

private fun makeRound(rnd: Random): RoundData {
    val animals = ANIMALS.shuffled(rnd).take(3)
    val hiders = HIDERS.shuffled(rnd).take(3)
    val depths = listOf(0.55f, 0.75f, 0.95f).shuffled(rnd)
    val xs = listOf(-105f, 0f, 105f)
    val offsets = listOf(-35f, -20f, 0f, 20f, 35f)
    val slots = (0..2).map { i ->
        Slot(animals[i], hiders[i], xs[i], offsets.random(rnd), depths[i])
    }
    return RoundData(slots, rnd.nextInt(3))
}

private val Sky = Color(0xFFCDEBFA)
private val Hill = Color(0xFF9ED58B)
private val Page = Color(0xFFE6F4E2)
private val Leaf = Color(0xFF2F6B2F)
private val Soil = Color(0xFF5A3A2A)

private const val TOTAL_ROUNDS = 5
private const val ANIMAL_DEPTH = 0.2f
private const val REVEAL_DP = 85f
private const val CENTER_DP = 60f

// ---------- Screen ----------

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
    var roundIndex by remember { mutableStateOf(0) }
    var gameId by remember { mutableStateOf(0) }
    var armed by remember(roundIndex, gameId) { mutableStateOf(false) }
    var amp by remember { mutableStateOf(430f) }

    val finished = roundIndex >= TOTAL_ROUNDS
    val data = remember(roundIndex, gameId) { makeRound(Random(System.nanoTime())) }
    val revealed = remember(roundIndex, gameId) { mutableStateListOf(false, false, false) }
    val target = data.slots[data.target].animal
    val found = revealed[data.target]

    val rawX = if (pose != null && neutral != null) pose.x - neutral.first else 0f
    val rawY = if (pose != null && neutral != null) pose.y - neutral.second else 0f
    val hx = rawX.coerceIn(-0.5f, 0.5f)
    val hy = rawY.coerceIn(-0.35f, 0.35f)

    val nearCenter = abs(hx) * amp < CENTER_DP
    val peekMask: List<Int> =
        if (trackingOn && armed && !finished) {
            data.slots.indices.filter { i ->
                val diff = data.slots[i].offset + hx * amp * (data.slots[i].depth + ANIMAL_DEPTH)
                abs(diff) >= REVEAL_DP && !revealed[i]
            }
        } else {
            emptyList()
        }

    fun reveal(i: Int) {
        revealed[i] = true
        val name = data.slots[i].animal.name
        onSay(if (i == data.target) "$name. Well done!" else name)
    }

    LaunchedEffect(nearCenter, roundIndex, gameId) {
        if (nearCenter) armed = true
    }
    LaunchedEffect(peekMask, roundIndex, gameId) {
        if (peekMask.isNotEmpty()) {
            delay(300)
            val first = if (data.target in peekMask) data.target else peekMask.first()
            peekMask.forEach { revealed[it] = true }
            val name = data.slots[first].animal.name
            onSay(if (first == data.target) "$name. Well done!" else name)
        }
    }
    LaunchedEffect(roundIndex, gameId) {
        if (!finished) {
            delay(700)
            onSay("Find the ${target.name}")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Page)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))

        if (finished) {
            Text("🎉 Great job!", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Leaf)
            Text("أحسنت! أنهيت كل الجولات", fontSize = 16.sp, color = Soil)
            Spacer(Modifier.height(24.dp))
            Button(onClick = {
                roundIndex = 0
                gameId += 1
            }) { Text("العب من جديد") }
        } else {
            Text(
                text = "Find the ${target.name}!",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = Leaf
            )
            Text(
                text = "ابحث عن ${target.arabic}   •   ${roundIndex + 1} / $TOTAL_ROUNDS",
                fontSize = 16.sp,
                color = Soil
            )
            Spacer(Modifier.height(12.dp))

            DepthScene(
                data = data,
                revealed = revealed,
                hx = hx,
                hy = hy,
                amp = amp,
                onTapSlot = { i ->
                    if (!revealed[i]) reveal(i) else onSay(data.slots[i].animal.name)
                }
            )

            Spacer(Modifier.height(12.dp))
            if (found) {
                Text(
                    text = "${target.name}  •  ${target.arabic}  ✅",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Leaf
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = { roundIndex += 1 }) {
                    Text(if (roundIndex == TOTAL_ROUNDS - 1) "إنهاء" else "التالي")
                }
            } else {
                Text(
                    text = if (trackingOn) "حرّك رأسك لتنظر خلف الأشياء… كل واحد يخفي حيوانًا"
                    else "اضغط على الأشجار والبيوت، أو شغّل تتبع الرأس",
                    fontSize = 15.sp,
                    color = Soil,
                    textAlign = TextAlign.Center
                )
            }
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
            Text("الحساسية: ${amp.roundToInt()}", fontSize = 14.sp, color = Soil)
            Slider(
                value = amp,
                onValueChange = { amp = it },
                valueRange = 200f..1200f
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

// ---------- Scene (layers by depth) ----------

@Composable
fun DepthScene(
    data: RoundData,
    revealed: List<Boolean>,
    hx: Float,
    hy: Float,
    amp: Float,
    onTapSlot: (Int) -> Unit
) {
    val sunX by animateFloatAsState(hx * amp * 0.9f, tween(60), label = "sun")
    val cloudX by animateFloatAsState(hx * amp * 0.8f, tween(60), label = "cloud")
    val mountX by animateFloatAsState(hx * amp * 0.65f, tween(60), label = "mount")
    val hillX by animateFloatAsState(hx * amp * 0.45f, tween(60), label = "hill")
    val nearX by animateFloatAsState(-hx * amp * 1.3f, tween(60), label = "near")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Sky)
    ) {
        // Far layers
        Text(
            text = "☀️",
            fontSize = 44.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 14.dp, end = 24.dp)
                .offset(x = sunX.dp)
        )
        Text(
            text = "☁️",
            fontSize = 50.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 30.dp, start = 30.dp)
                .offset(x = cloudX.dp)
        )
        Text(
            text = "☁️",
            fontSize = 36.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .offset(x = (cloudX * 1.1f).dp)
        )
        Text(
            text = "⛰️",
            fontSize = 120.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 90.dp)
                .offset(x = mountX.dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .requiredWidth(1200.dp)
                .height(150.dp)
                .offset(x = hillX.dp)
                .clip(RoundedCornerShape(topStart = 600.dp, topEnd = 600.dp))
                .background(Hill)
        )

        // Middle layer: the hidden animals
        data.slots.forEachIndexed { i, slot ->
            AnimalLayer(slot, revealed[i], hx, amp) { onTapSlot(i) }
        }

        // Near layer: the things they hide behind
        data.slots.forEachIndexed { i, slot ->
            HiderLayer(slot, revealed[i], hx, hy, amp) { onTapSlot(i) }
        }

        // Foreground flowers
        Text(
            text = "🌼   🌸   🌼   🌸   🌼   🌸   🌼   🌸",
            fontSize = 40.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .requiredWidth(900.dp)
                .offset(x = nearX.dp, y = 8.dp)
        )
    }
}

@Composable
private fun BoxScope.AnimalLayer(
    slot: Slot,
    isRevealed: Boolean,
    hx: Float,
    amp: Float,
    onTap: () -> Unit
) {
    val ax by animateFloatAsState(hx * amp * ANIMAL_DEPTH, tween(60), label = "ax")
    val pop by animateFloatAsState(if (isRevealed) 1.3f else 1f, label = "pop")
    Text(
        text = slot.animal.emoji,
        fontSize = 56.sp,
        modifier = Modifier
            .align(Alignment.Center)
            .offset(x = (slot.x + slot.offset + ax).dp, y = 62.dp)
            .scale(pop)
            .clickable(onClick = onTap)
    )
}

@Composable
private fun BoxScope.HiderLayer(
    slot: Slot,
    isRevealed: Boolean,
    hx: Float,
    hy: Float,
    amp: Float,
    onTap: () -> Unit
) {
    val hiderX by animateFloatAsState(-hx * amp * slot.depth, tween(60), label = "hiderX")
    val hiderY by animateFloatAsState(-hy * amp * 0.2f, tween(60), label = "hiderY")
    val diff = slot.offset + hx * amp * (slot.depth + ANIMAL_DEPTH)
    val dir = remember(isRevealed) { if (diff >= 0f) -1f else 1f }
    val slide by animateFloatAsState(if (isRevealed) 110f else 0f, tween(350), label = "slide")
    Text(
        text = slot.hider,
        fontSize = 110.sp,
        modifier = Modifier
            .align(Alignment.Center)
            .offset(x = (slot.x + hiderX + dir * slide).dp, y = (30f + hiderY).dp)
            .clickable(onClick = onTap)
    )
}
