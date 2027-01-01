package com.pocketdesk.app

import android.os.Bundle
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.height
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

private val colors = darkColorScheme(
    primary = Blue,
    secondary = Violet,
    secondaryContainer = Color(0xFF2A2154),
    onSecondaryContainer = Color(0xFFE6DEFF),
    background = Night,
    surface = Night,
)

class MainActivity : ComponentActivity() {
    private val connection: Connection by viewModels()

    // The microphone never stays on while the app is in the background.
    override fun onStop() {
        super.onStop()
        connection.stopMic()
    }

    override fun onStart() {
        super.onStart()
        connection.retryNow()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) { App(connection) }
            }
        }
    }
}

@Composable
private fun App(connection: Connection) {
    val context = LocalContext.current
    var update by rememberSaveable { mutableStateOf<String?>(null) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val version = update
        if (granted && version != null) notifyUpdate(context, version)
    }
    LaunchedEffect(Unit) {
        val found = withContext(Dispatchers.IO) { findUpdate(context) } ?: return@LaunchedEffect
        update = found
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            notifyUpdate(context, found)
        }
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    var preview by rememberSaveable { mutableStateOf(false) }
    val state = connection.state
    val connected = state == State.Connected
    LaunchedEffect(connected) { if (connected) preview = false }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF121B3D), Night, Night)))
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Header(connection, connected, preview || (connection.live && !connected)) {
            if (preview) preview = false else connection.disconnect()
        }
        update?.let { version ->
            Button(
                onClick = { runCatching { context.startActivity(downloadPage()) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("নতুন আপডেট $version এসেছে। ডাউনলোড করুন") }
        }
        if (connection.message.isNotEmpty()) Text(connection.message)

        if (connected || preview || connection.live) {
            Tabs(tab) { tab = it }
            Column(Modifier.weight(1f)) {
                if (tab == 0) {
                    MouseScreen(connection)
                } else if (tab == 2) {
                    MicScreen(connection)
                } else {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) { Typing(connection) }
                }
            }
        } else {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (state) {
                    State.Idle -> {
                        Find(connection)
                        TextButton(onClick = { preview = true }) { Text("PC ছাড়া ডিজাইন দেখুন") }
                    }
                    State.Connecting -> {
                        Text("কানেক্ট হচ্ছে…")
                        TextButton(onClick = connection::disconnect) { Text("বন্ধ করুন") }
                    }
                    is State.Verify -> Verify(connection, state)
                    State.Connected -> Unit
                }
            }
        }
    }
}

@Composable
private fun Header(connection: Connection, connected: Boolean, closable: Boolean, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("PocketDesk", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(8.dp).background(if (connected) Color(0xFF35E0A1) else Color(0xFF7A83A6), CircleShape))
                Text(
                    when {
                        connected -> "কানেক্টেড" + (connection.latency?.let { " • $it ms" } ?: "") +
                            (if (connection.micOn) " • 🎤 মাইক চালু" else "")
                        connection.live -> "আবার কানেক্ট হচ্ছে…"
                        closable -> "প্রিভিউ, PC-তে কিছু যাবে না"
                        else -> "কানেক্ট নেই"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (connected || closable) TextButton(onClick = onClose) { Text(if (connected || connection.live) "Disconnect" else "বন্ধ") }
    }
}

@Composable
private fun Tabs(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF111833), RoundedCornerShape(20.dp)).padding(4.dp),
    ) {
        listOf("মাউস", "কিবোর্ড", "মাইক").forEachIndexed { index, label ->
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (index == selected) Brush.horizontalGradient(listOf(Blue, Violet))
                        else SolidColor(Color.Transparent),
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun Find(connection: Connection) {
    var host by rememberSaveable { mutableStateOf(connection.savedHost ?: "") }
    Text("Wi-Fi: ফোন ও PC একই network-এ রাখুন।\nUSB: cable লাগিয়ে USB tethering চালু করুন।")
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = host,
        onValueChange = { host = it.trim() },
        label = { Text("PC-র IP, যেমন 192.168.0.105") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
    )
    if (focused) {
        connection.hosts.forEach { saved ->
            FilledTonalButton(onClick = { host = saved }, modifier = Modifier.fillMaxWidth()) { Text(saved) }
        }
    }
    Button(onClick = { connection.find(host) }, enabled = host.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Text("কানেক্ট")
    }
    if (connection.savedHost != null) TextButton(onClick = connection::forget) { Text("সেভ করা PC মুছুন") }
}

@Composable
private fun Verify(connection: Connection, state: State.Verify) {
    var code by rememberSaveable { mutableStateOf("") }
    Text("PC-র Security ID-এর সাথে মিলিয়ে দেখুন। না মিললে কানেক্ট করবেন না।")
    Text(state.fingerprint.take(16).chunked(4).joinToString(" "), style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(
        value = code,
        onValueChange = { code = it.filter(Char::isDigit).take(6) },
        label = { Text("৬ সংখ্যার pairing code") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = { connection.pair(state.host, state.fingerprint, code) },
        enabled = code.length == 6,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("মিলেছে, pair করুন") }
    TextButton(onClick = connection::disconnect) { Text("বাতিল") }
}

@Composable
private fun Typing(connection: Connection) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Switch(checked = connection.liveTyping, onCheckedChange = connection::changeLiveTyping)
        Text(if (connection.liveTyping) "লাইভ টাইপিং" else "লিখে \"পাঠান\" চাপুন", Modifier.weight(1f))
        TextButton(onClick = connection::clearDraft) { Text("বক্স খালি") }
    }
    // Fixed height: long text scrolls inside the box and stays editable.
    OutlinedTextField(
        value = connection.draft,
        onValueChange = connection::edit,
        label = { Text("এখানে লিখুন বা mic চাপুন") },
        modifier = Modifier.fillMaxWidth().height(220.dp),
    )
    if (!connection.liveTyping) {
        Button(onClick = connection::syncNow, modifier = Modifier.fillMaxWidth()) { Text("পাঠান") }
    }

    @Composable
    fun Keys(vararg keys: Pair<String, () -> Unit>) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.forEach { (label, action) ->
                FilledTonalButton(onClick = action, modifier = Modifier.weight(1f)) { Text(label) }
            }
        }
    }
    Keys("Enter" to connection::enter, "⌫" to connection::backspace)
    Keys(
        "←" to { connection.cursorKey("left") }, "↑" to { connection.cursorKey("up") },
        "↓" to { connection.cursorKey("down") }, "→" to { connection.cursorKey("right") },
    )
    Keys("Copy" to { connection.key("c", true) }, "Paste" to { connection.cursorKey("v", true) })
}
