package com.pocketdesk.app

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.hypot

val Night = Color(0xFF070B18)
val Blue = Color(0xFF4F7CFF)
val Violet = Color(0xFF8B5CF6)

private const val SCROLL_STEP = 120

/** Laid out like a real mouse: click keys and scroll on top, pointer pad below. */
@Composable
fun MouseScreen(connection: Connection) {
    var speed by rememberSaveable { mutableFloatStateOf(1.6f) }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        // Deliver touches as they happen instead of once per screen frame.
        if (Build.VERSION.SDK_INT >= 30) view.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER)
        // Stop Wi-Fi power saving from holding packets back while the mouse is open.
        val wifi = view.context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        val lock = wifi.createWifiLock(mode, "pocketdesk:mouse").apply { acquire() }
        onDispose {
            view.keepScreenOn = false
            if (Build.VERSION.SDK_INT >= 30) view.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_NONE)
            lock.release()
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(190.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClickKey(
                "LEFT", RoundedCornerShape(topStart = 90.dp, topEnd = 14.dp, bottomStart = 22.dp, bottomEnd = 14.dp),
                Modifier.weight(1f).fillMaxHeight(),
            ) { connection.button("left", it) }
            Column(Modifier.width(72.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScrollKey("▲", Modifier.weight(1f)) { connection.scroll(0, SCROLL_STEP) }
                ScrollKey("▼", Modifier.weight(1f)) { connection.scroll(0, -SCROLL_STEP) }
            }
            ClickKey(
                "RIGHT", RoundedCornerShape(topStart = 14.dp, topEnd = 90.dp, bottomStart = 14.dp, bottomEnd = 22.dp),
                Modifier.weight(1f).fillMaxHeight(),
            ) { connection.button("right", it) }
        }

        Pad(connection, speed, Modifier.weight(1f).fillMaxWidth())

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("গতি", fontSize = 13.sp)
            Slider(
                value = speed,
                onValueChange = { speed = it },
                valueRange = 0.6f..3.5f,
                modifier = Modifier.weight(1f).padding(start = 12.dp),
            )
        }
    }
}

/** Calls onPress(true) on touch and onPress(false) on release, even if cancelled. */
private fun Modifier.press(onPress: (Boolean) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown()
        onPress(true)
        try {
            do {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        } finally {
            onPress(false)
        }
    }
}

@Composable
private fun Key(shape: Shape, modifier: Modifier, onPress: (Boolean) -> Unit, content: @Composable () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val view = LocalView.current
    val action by rememberUpdatedState(onPress)
    val top by animateColorAsState(if (pressed) Blue else Color(0xFF1C2750), label = "top")
    val bottom by animateColorAsState(if (pressed) Violet else Color(0xFF0F1530), label = "bottom")
    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .border(1.dp, Brush.verticalGradient(listOf(Blue.copy(alpha = 0.7f), Violet.copy(alpha = 0.15f))), shape)
            .press { down ->
                pressed = down
                if (down) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                action(down)
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun ClickKey(label: String, shape: Shape, modifier: Modifier, onPress: (Boolean) -> Unit) {
    Key(shape, modifier, onPress) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 3.sp)
    }
}

/** One wheel notch per tap; repeats while held. */
@Composable
private fun ScrollKey(label: String, modifier: Modifier, onStep: () -> Unit) {
    var held by remember { mutableStateOf(false) }
    val step by rememberUpdatedState(onStep)
    androidx.compose.runtime.LaunchedEffect(held) {
        if (!held) return@LaunchedEffect
        step()
        delay(300)
        while (true) {
            step()
            delay(70)
        }
    }
    Key(RoundedCornerShape(24.dp), modifier.fillMaxWidth(), { held = it }) {
        Text(label, fontSize = 22.sp)
    }
}

@Composable
private fun Pad(connection: Connection, speed: Float, modifier: Modifier) {
    var touch by remember { mutableStateOf<Offset?>(null) }
    val currentSpeed by rememberUpdatedState(speed)
    val view = LocalView.current
    val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 60.dp, bottomEnd = 60.dp)

    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF111A3A), Color(0xFF0B1026))))
            .border(1.dp, Brush.linearGradient(listOf(Blue.copy(alpha = 0.6f), Violet.copy(alpha = 0.6f))), shape)
            .pointerInput(connection) {
                val pad = Touchpad()
                var scrollX = 0f
                var scrollY = 0f
                fun run(actions: List<PadAction>) = actions.forEach { action ->
                    when (action) {
                        is PadAction.Move -> {
                            // A little acceleration: fast swipes travel further.
                            val boost = 1f + (hypot(action.dx, action.dy) / 25f).coerceAtMost(1f)
                            connection.move(action.dx * currentSpeed * boost, action.dy * currentSpeed * boost)
                        }
                        is PadAction.Scroll -> {
                            // Content follows the fingers, as on a phone.
                            scrollX -= action.dx * 5f
                            scrollY += action.dy * 5f
                            val x = scrollX.toInt()
                            val y = scrollY.toInt()
                            scrollX -= x
                            scrollY -= y
                            connection.scroll(x, y)
                        }
                        is PadAction.Button -> connection.button(action.name, action.down)
                    }
                }
                awaitEachGesture {
                    var time = 0L
                    var finished = false
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.filter { it.pressed }
                                .map { Finger(it.id.value, it.position.x.toDp().value, it.position.y.toDp().value) }
                            time = event.changes.first().uptimeMillis
                            touch = event.changes.firstOrNull { it.pressed }?.position
                            val actions = pad.update(fingers, time)
                            if (actions.any { it is PadAction.Button && it.down }) {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                            run(actions)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        finished = true
                    } finally {
                        touch = null
                        if (!finished) run(pad.finish(time, cancelled = true))
                    }
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier.matchParentSize().graphicsLayer {}.drawBehind {
                val gap = 26.dp.toPx()
                var y = gap
                while (y < size.height) {
                    var x = gap
                    while (x < size.width) {
                        drawCircle(Color.White.copy(alpha = 0.06f), 1.5.dp.toPx(), Offset(x, y))
                        x += gap
                    }
                    y += gap
                }
            },
        )
        Box(
            Modifier.matchParentSize().graphicsLayer {}.drawBehind {
                touch?.let { drawCircle(Violet.copy(alpha = 0.3f), 46.dp.toPx(), it) }
            },
        )
        Text(
            "ট্যাপ: ক্লিক  •  ২ আঙুল: রাইট ক্লিক / স্ক্রল\nট্যাপ করে ধরে টানুন: ড্র্যাগ",
            color = Color.White.copy(alpha = 0.4f),
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 22.dp),
        )
    }
}
