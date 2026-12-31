package com.pocketdesk.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

private val colors = darkColorScheme(
    primary = Color(0xFF4F7CFF),
    secondaryContainer = Color(0xFF3B2A6E),
    background = Color(0xFF070B18),
    surface = Color(0xFF070B18),
)

class MainActivity : ComponentActivity() {
    private val connection: Connection by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .safeDrawingPadding()
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text("PocketDesk", style = MaterialTheme.typography.headlineMedium)
                        if (connection.message.isNotEmpty()) Text(connection.message)
                        when (val state = connection.state) {
                            State.Idle -> Find(connection)
                            State.Connecting -> {
                                Text("কানেক্ট হচ্ছে…")
                                TextButton(onClick = connection::disconnect) { Text("বন্ধ করুন") }
                            }
                            is State.Verify -> Verify(connection, state)
                            State.Connected -> Typing(connection)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Find(connection: Connection) {
    var host by rememberSaveable { mutableStateOf(connection.savedHost ?: "") }
    Text("Wi-Fi: ফোন ও PC একই network-এ রাখুন।\nUSB: cable লাগিয়ে USB tethering চালু করুন।")
    OutlinedTextField(
        value = host,
        onValueChange = { host = it.trim() },
        label = { Text("PC-র IP, যেমন 192.168.0.105") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth(),
    )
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
    var field by remember { mutableStateOf(TextFieldValue()) }
    val sync = remember { TextSync() }

    LaunchedEffect(connection.session) {
        sync.reset()
        field = TextFieldValue()
    }

    // Send what is still composing, then start a fresh buffer before a PC key.
    fun press(key: String, ctrl: Boolean = false) {
        connection.apply(sync.flush(field.text))
        sync.reset()
        field = TextFieldValue()
        connection.key(key, ctrl)
    }

    Text("কানেক্টেড" + (connection.latency?.let { " • round trip $it ms" } ?: ""))
    OutlinedTextField(
        value = field,
        onValueChange = {
            field = it
            val composing = it.composition
            connection.apply(sync.update(it.text, composing?.min, composing?.max))
        },
        label = { Text("এখানে লিখুন বা mic চাপুন") },
        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
    )

    @Composable
    fun Keys(vararg keys: Pair<String, () -> Unit>) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.forEach { (label, action) ->
                FilledTonalButton(onClick = action, modifier = Modifier.weight(1f)) { Text(label) }
            }
        }
    }
    Keys("Enter" to { press("enter") }, "⌫" to { press("backspace") })
    Keys("←" to { press("left") }, "↑" to { press("up") }, "↓" to { press("down") }, "→" to { press("right") })
    Keys("Copy" to { press("c", true) }, "Paste" to { press("v", true) })
    TextButton(onClick = connection::disconnect) { Text("Disconnect") }
}
