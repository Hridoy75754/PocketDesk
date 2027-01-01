package com.pocketdesk.app

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

private const val PORT = 47800

sealed interface State {
    data object Idle : State
    data object Connecting : State
    data class Verify(val host: String, val fingerprint: String) : State
    data object Connected : State
}

private fun fingerprintOf(cert: X509Certificate): String =
    MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02X".format(it) }

/** Accepts exactly one certificate: the one the user confirmed. */
@SuppressLint("CustomX509TrustManager")
private class Pinned(private val expected: String?, private val seen: (String) -> Unit = {}) : X509TrustManager {
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        val actual = fingerprintOf(chain[0])
        seen(actual)
        if (actual != expected) throw CertificateException("Unknown PC certificate")
    }

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
        throw CertificateException()

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

private object NoDelaySockets : SocketFactory() {
    private val base = getDefault()
    private fun Socket.fast() = apply { tcpNoDelay = true }
    override fun createSocket(): Socket = base.createSocket().fast()
    override fun createSocket(host: String, port: Int): Socket = base.createSocket(host, port).fast()
    override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket =
        base.createSocket(host, port, local, localPort).fast()
    override fun createSocket(host: InetAddress, port: Int): Socket = base.createSocket(host, port).fast()
    override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket =
        base.createSocket(host, port, local, localPort).fast()
}

private fun tls(trust: X509TrustManager): SSLContext =
    SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }

class Connection(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var socket: WebSocket? = null
    private val mic = Mic()
    // Wi-Fi power saving causes gaps in live audio.
    private val micWifi = (app.getSystemService(Context.WIFI_SERVICE) as WifiManager)
        .createWifiLock(
            if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF,
            "pocketdesk:mic",
        ).apply { setReferenceCounted(false) }
    var micOn by mutableStateOf(false)
        private set
    private var attempt = 0
    private var sequence = 0
    private var retryMs = 500L

    var state by mutableStateOf<State>(State.Idle)
        private set
    var message by mutableStateOf("")
        private set
    var latency by mutableStateOf<Long?>(null)
        private set
    /** True from the first success until the user disconnects, across reconnects. */
    var live by mutableStateOf(false)
        private set
    var hosts by mutableStateOf(store.hosts())
        private set

    // The typed text lives here, so switching tabs or apps does not erase it.
    private val sync = TextSync()
    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var draft by mutableStateOf(TextFieldValue())
        private set
    var liveTyping by mutableStateOf(settings.getBoolean("liveTyping", true))
        private set
    // A short wait lets the keyboard finish rewriting a word before it is sent.
    private val syncLater = Runnable { syncNow() }

    fun edit(value: TextFieldValue) {
        val changed = value.text != draft.text
        draft = value
        if (changed && liveTyping) {
            main.removeCallbacks(syncLater)
            main.postDelayed(syncLater, 150)
        }
    }

    /** Sends the difference between the box and what the PC already received. */
    fun syncNow() {
        main.removeCallbacks(syncLater)
        if (state == State.Connected) apply(sync.flush(draft.text))
    }

    fun changeLiveTyping(on: Boolean) {
        liveTyping = on
        settings.edit().putBoolean("liveTyping", on).apply()
        if (on) syncNow()
    }

    /** Empties the box without deleting anything on the PC. */
    fun clearDraft() {
        main.removeCallbacks(syncLater)
        sync.reset()
        draft = TextFieldValue()
    }

    fun enter() {
        val text = draft.text + "\n"
        edit(TextFieldValue(text, TextRange(text.length)))
        if (liveTyping) syncNow()
    }

    fun backspace() {
        if (draft.text.isEmpty()) return key("backspace")
        val text = draft.text.dropLast(TextSync.units(draft.text).last().length)
        edit(TextFieldValue(text, TextRange(text.length)))
    }

    /** A key that moves the PC cursor; the box can no longer be matched to the PC. */
    fun cursorKey(name: String, ctrl: Boolean = false) {
        if (liveTyping) syncNow()
        clearDraft()
        key(name, ctrl)
    }

    /** Called when the app returns to the screen: do not wait out the backoff. */
    fun retryNow() {
        if (!live || state != State.Connecting) return
        val trusted = store.load() ?: return
        main.removeCallbacksAndMessages(null)
        open(trusted, null)
    }

    var savedHost by mutableStateOf(store.load()?.host)
        private set

    private val pinger = object : Runnable {
        override fun run() {
            send(JSONObject().put("t", "ping").put("id", SystemClock.elapsedRealtime()))
            main.postDelayed(this, 2000)
        }
    }

    init {
        store.load()?.let { open(it, null) }
    }

    /** First contact: read the certificate fingerprint without sending any data. */
    fun find(host: String) {
        disconnect()
        val trusted = store.load()
        if (trusted != null && trusted.host == host) return open(trusted, null)
        state = State.Connecting
        val mine = attempt
        thread {
            var found: String? = null
            runCatching {
                Socket().use { raw ->
                    raw.connect(InetSocketAddress(host, PORT), 5000)
                    raw.soTimeout = 5000
                    val secure = tls(Pinned(null) { found = it })
                        .socketFactory.createSocket(raw, host, PORT, true) as SSLSocket
                    secure.startHandshake()
                }
            }
            main.post {
                if (mine != attempt) return@post
                val fingerprint = found
                if (fingerprint != null) {
                    message = ""
                    state = State.Verify(host, fingerprint)
                } else {
                    message = "PC পাওয়া যায়নি। IP, network ও firewall দেখুন।"
                    state = State.Idle
                }
            }
        }
    }

    fun pair(host: String, fingerprint: String, code: String) =
        open(TrustedPc(host, fingerprint, "", ""), code)

    private fun open(pc: TrustedPc, code: String?) {
        socket?.cancel()
        val mine = ++attempt
        state = State.Connecting
        val trust = Pinned(pc.fingerprint)
        val client = OkHttpClient.Builder()
            // Without this, TCP holds back small packets and the pointer stutters.
            .socketFactory(NoDelaySockets)
            .sslSocketFactory(tls(trust).socketFactory, trust)
            // The certificate is pinned, so its name does not need to match the IP.
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(5, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()

        val request = Request.Builder().url("https://${pc.host}:$PORT/ws").build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            private fun onMain(block: () -> Unit) {
                main.post { if (mine == attempt) block() }
            }

            override fun onOpen(webSocket: WebSocket, response: Response) {
                val hello = JSONObject().put("v", 1)
                if (code == null) {
                    hello.put("t", "hello").put("deviceId", pc.deviceId).put("token", pc.token)
                } else {
                    hello.put("t", "pair").put("code", code).put("deviceName", Build.MODEL)
                }
                webSocket.send(hello.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) = onMain {
                val json = runCatching { JSONObject(text) }.getOrNull() ?: return@onMain
                when (json.optString("t")) {
                    "paired" -> {
                        remember(pc.host)
                        val trusted = pc.copy(deviceId = json.getString("deviceId"), token = json.getString("token"))
                        store.save(trusted)
                        savedHost = trusted.host
                        connected()
                    }
                    "welcome" -> {
                        remember(pc.host)
                        connected()
                    }
                    "pong" -> latency = SystemClock.elapsedRealtime() - json.optLong("id")
                    "error" -> if (json.optString("reason") == "unauthorized") {
                        forget()
                        message = "Code ভুল বা পুরোনো। PC-তে P চেপে নতুন code নিন।"
                    } else {
                        message = "PC: ${json.optString("reason")}"
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, closeCode: Int, reason: String) = onMain { lost() }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = onMain { lost() }
        })
    }

    private fun connected() {
        retryMs = 500
        pendingX = 0f
        pendingY = 0f
        message = ""
        live = true
        state = State.Connected
        if (liveTyping) syncNow()
        main.removeCallbacks(pinger)
        main.post(pinger)
    }

    /** Reconnects to a trusted PC with exponential backoff. */
    private fun lost() {
        mic.stop()
        micWifi.release()
        micOn = false
        main.removeCallbacks(pinger)
        latency = null
        val trusted = store.load()
        val mine = ++attempt
        socket?.cancel()
        if (trusted == null) {
            live = false
            state = State.Idle
            message = "সংযোগ হয়নি।"
            return
        }
        state = State.Connecting
        message = "আবার কানেক্ট করার চেষ্টা চলছে…"
        main.postDelayed({ if (mine == attempt) open(trusted, null) }, retryMs)
        retryMs = (retryMs * 2).coerceAtMost(10_000)
    }

    fun disconnect() {
        stopMic()
        live = false
        attempt++
        main.removeCallbacksAndMessages(null)
        socket?.close(1000, null)
        socket = null
        latency = null
        message = ""
        state = State.Idle
    }

    fun forget() {
        disconnect()
        store.clear()
        savedHost = null
    }

    private fun remember(host: String) {
        store.remember(host)
        hosts = store.hosts()
    }

    private fun send(json: JSONObject) {
        if (state == State.Connected) socket?.send(json.toString())
    }

    fun apply(edits: List<Edit>) = edits.forEach { edit ->
        when (edit) {
            is Edit.Backspace -> repeat(edit.count) { key("backspace") }
            is Edit.Insert -> send(JSONObject().put("t", "text").put("seq", ++sequence).put("s", edit.text))
        }
    }

    private var pendingX = 0f
    private var pendingY = 0f

    /** Sent at once. Only when the network is backed up is movement merged; fractions carry over. */
    fun move(dx: Float, dy: Float) {
        pendingX += dx
        pendingY += dy
        if ((socket?.queueSize() ?: 0L) < 2_000) flush()
    }

    private fun flush() {
        val x = pendingX.toInt()
        val y = pendingY.toInt()
        if (x == 0 && y == 0) return
        pendingX -= x
        pendingY -= y
        send(JSONObject().put("t", "move").put("dx", x).put("dy", y))
    }

    fun button(name: String, down: Boolean) {
        flush()
        send(JSONObject().put("t", "button").put("b", name).put("down", down))
    }

    fun scroll(dx: Int, dy: Int) {
        flush()
        if (dx != 0 || dy != 0) send(JSONObject().put("t", "scroll").put("dx", dx).put("dy", dy))
    }

    /** The caller must already hold the microphone permission. */
    fun startMic() {
        if (state != State.Connected) return
        val target = socket ?: return
        micOn = mic.start { frame ->
            // Drop audio instead of queueing it when the network is slow.
            if (target.queueSize() < 32_000) target.send(frame.toByteString())
        }
        if (micOn) micWifi.acquire() else message = "মাইক চালু করা যায়নি।"
    }

    fun stopMic() {
        if (!micOn) return
        mic.stop()
        micWifi.release()
        micOn = false
        send(JSONObject().put("t", "mic").put("on", false))
    }

    fun key(name: String, ctrl: Boolean = false) {
        val json = JSONObject().put("t", "key").put("seq", ++sequence).put("k", name)
        if (ctrl) json.put("mods", JSONArray().put("ctrl"))
        send(json)
    }

    override fun onCleared() = disconnect()
}
