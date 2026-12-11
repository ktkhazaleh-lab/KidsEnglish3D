package com.khaled.kidsenglish

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.SceneView
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Size
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberEnvironmentLoader
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberModelInstance
import io.github.sceneview.rememberModelLoader
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                WorldScreen()
            }
        }
    }
}

// ---------- Phone orientation (gyroscope) ----------

/** Latest phone orientation as a quaternion [w, x, y, z]. */
class PhoneOrientation {
    @Volatile var q: FloatArray = floatArrayOf(1f, 0f, 0f, 0f)
    @Volatile var available: Boolean = false
}

@Composable
fun rememberPhoneOrientation(): PhoneOrientation {
    val context = LocalContext.current
    val state = remember { PhoneOrientation() }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val out = FloatArray(4)
                SensorManager.getQuaternionFromVector(out, event.values)
                state.q = out
                state.available = true
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { manager.unregisterListener(listener) }
    }
    return state
}

// Quaternion helpers. Arrays are [w, x, y, z].
private fun qMul(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
    a[0] * b[0] - a[1] * b[1] - a[2] * b[2] - a[3] * b[3],
    a[0] * b[1] + a[1] * b[0] + a[2] * b[3] - a[3] * b[2],
    a[0] * b[2] - a[1] * b[3] + a[2] * b[0] + a[3] * b[1],
    a[0] * b[3] + a[1] * b[2] - a[2] * b[1] + a[3] * b[0]
)

private fun qConj(a: FloatArray): FloatArray = floatArrayOf(a[0], -a[1], -a[2], -a[3])

private fun qNormalize(a: FloatArray): FloatArray {
    val n = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2] + a[3] * a[3])
    return if (n < 1e-6f) floatArrayOf(1f, 0f, 0f, 0f)
    else floatArrayOf(a[0] / n, a[1] / n, a[2] / n, a[3] / n)
}

private fun qAxisY(angle: Float) = floatArrayOf(cos(angle / 2f), 0f, sin(angle / 2f), 0f)
private fun qAxisX(angle: Float) = floatArrayOf(cos(angle / 2f), sin(angle / 2f), 0f, 0f)

// Sensor world is Z-up; the 3D scene is Y-up. This rotates between them.
private val Q_SENSOR_TO_SCENE = floatArrayOf(0.70710678f, -0.70710678f, 0f, 0f)

/** Mutable look state, read every frame without triggering recomposition. */
class LookState {
    var reference: FloatArray? = null
    var smoothed: FloatArray? = null
    var touchYaw = 0f
    var touchPitch = 0f
}

// ---------- Screen ----------

@Composable
fun WorldScreen() {
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val materialLoader = rememberMaterialLoader(engine)
    val environmentLoader = rememberEnvironmentLoader(engine)
    val cameraNode = rememberCameraNode(engine) {
        position = Position(x = 0f, y = 0.9f, z = 0f)
    }
    val orientation = rememberPhoneOrientation()
    val look = remember { LookState() }

    val groundMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(Color(0xFFD9C08A), roughness = 0.9f)
    }
    val fox = rememberModelInstance(modelLoader, "models/fox.glb")
    val duck = rememberModelInstance(modelLoader, "models/duck.glb")

    Box(modifier = Modifier.fillMaxSize()) {
        SceneView(
            modifier = Modifier.fillMaxSize(),
            engine = engine,
            modelLoader = modelLoader,
            materialLoader = materialLoader,
            environmentLoader = environmentLoader,
            cameraNode = cameraNode,
            cameraManipulator = null,
            autoCenterContent = false,
            onFrame = {
                if (orientation.available) {
                    val current = orientation.q
                    if (look.reference == null) look.reference = current.copyOf()
                    val ref = look.reference!!

                    // Smooth the sensor a little to remove jitter.
                    val prev = look.smoothed
                    val blended = if (prev == null) {
                        current.copyOf()
                    } else {
                        val dot = prev[0] * current[0] + prev[1] * current[1] +
                            prev[2] * current[2] + prev[3] * current[3]
                        val sign = if (dot < 0f) -1f else 1f
                        qNormalize(
                            floatArrayOf(
                                prev[0] * 0.65f + sign * current[0] * 0.35f,
                                prev[1] * 0.65f + sign * current[1] * 0.35f,
                                prev[2] * 0.65f + sign * current[2] * 0.35f,
                                prev[3] * 0.65f + sign * current[3] * 0.35f
                            )
                        )
                    }
                    look.smoothed = blended

                    // Rotation since the last "recenter", moved into scene axes.
                    val delta = qMul(blended, qConj(ref))
                    var scene = qMul(qMul(Q_SENSOR_TO_SCENE, delta), qConj(Q_SENSOR_TO_SCENE))
                    scene = qMul(qMul(qAxisY(look.touchYaw), scene), qAxisX(look.touchPitch))
                    scene = qNormalize(scene)
                    cameraNode.quaternion = Quaternion(scene[1], scene[2], scene[3], scene[0])
                } else {
                    val q = qNormalize(qMul(qAxisY(look.touchYaw), qAxisX(look.touchPitch)))
                    cameraNode.quaternion = Quaternion(q[1], q[2], q[3], q[0])
                }
            }
        ) {
            // Ground
            CubeNode(
                size = Size(40f, 0.1f, 40f),
                materialInstance = groundMaterial,
                position = Position(0f, -0.05f, 0f)
            )

            // In front of you
            fox?.let {
                ModelNode(
                    modelInstance = it,
                    scaleToUnits = 1.3f,
                    position = Position(0f, 0f, -3f)
                )
            }
            // To your right
            duck?.let {
                ModelNode(
                    modelInstance = it,
                    scaleToUnits = 0.9f,
                    position = Position(3f, 0.45f, -1f),
                    rotation = Rotation(y = -60f)
                )
            }
        }

        // Touch fallback: drag to look around. Also works when there is no gyroscope.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        look.touchYaw -= drag.x * 0.005f
                        look.touchPitch = (look.touchPitch - drag.y * 0.005f)
                            .coerceIn(-1.2f, 1.2f)
                    }
                }
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 48.dp, start = 16.dp, end = 16.dp)
                .background(Color(0x66000000))
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "تجربة العالم ثلاثي الأبعاد",
                color = Color.White,
                fontSize = 18.sp,
                textAlign = TextAlign.Center
            )
            Text(
                text = "دوّر الهاتف حولك لتنظر في العالم، أو اسحب بإصبعك",
                color = Color.White,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }

        Button(
            onClick = {
                look.reference = orientation.q.copyOf()
                look.smoothed = null
                look.touchYaw = 0f
                look.touchPitch = 0f
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 48.dp)
        ) {
            Text("ضبط الاتجاه")
        }
    }
}
