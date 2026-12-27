package com.shiva.vyomplus

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shiva.vyomplus.net.Finder
import com.shiva.vyomplus.net.GtvPairing
import com.shiva.vyomplus.net.GtvRemote
import com.shiva.vyomplus.net.GtvStore
import com.shiva.vyomplus.net.Pairing
import com.shiva.vyomplus.net.PairingStore
import com.shiva.vyomplus.net.VyomClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Conn { Unpaired, Connecting, Connected, Reconnecting, Rejected }
enum class Events { Unknown, Live, Unsupported }

data class UiState(
    val pairing: Pairing? = null,
    val conn: Conn = Conn.Unpaired,
    val tvInput: Boolean = false,
    val tvApi: Int = 0,
    /** 0 means the TV app is too old to open apps, search, play or switch off by voice. */
    val tvVoice: Int = 0,
    val events: Events = Events.Unknown,
    val error: String? = null,
    /** Address of the Google TV paired for direct remote control. */
    val google: String? = null,
    val googleName: String? = null,
    /** A code is showing on the TV and is being waited for. */
    val codeWanted: Boolean = false,
    val busy: Boolean = false,
    /** The paired Google TV is answering right now. */
    val googleOnline: Boolean = false,
)

data class LogEntry(val time: String, val text: String)

class VyomViewModel(private val app: Application) : AndroidViewModel(app) {
    private val store = PairingStore(app)
    private val _ui = MutableStateFlow(UiState(pairing = store.load(), google = GtvStore(app).host(), googleName = GtvStore(app).name()))
    val ui: StateFlow<UiState> = _ui
    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())
    val log: StateFlow<List<LogEntry>> = _log

    private var loopJob: Job? = null
    private var eventsJob: Job? = null
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    // mouse / scroll deltas are coalesced so the TV is not flooded
    private val lock = Any()
    private var ax = 0f
    private var ay = 0f
    private var sy = 0f

    init {
        VyomClient.useWifi(app)
        startLoop()
        viewModelScope.launch(Dispatchers.IO) {
            var tick = 0
            while (isActive) {
                delay(33)
                tick++
                val p = _ui.value.pairing
                if (p == null || _ui.value.conn != Conn.Connected) continue
                var mx = 0f
                var my = 0f
                var sc = 0f
                synchronized(lock) {
                    mx = ax; my = ay; ax = 0f; ay = 0f
                    if (tick % 8 == 0) { sc = sy; sy = 0f }
                }
                if (mx != 0f || my != 0f) post(p, JSONObject().put("t", "move").put("dx", mx.toDouble()).put("dy", my.toDouble()), null)
                if (sc != 0f) post(p, JSONObject().put("t", "scroll").put("dy", sc.toDouble()), null)
            }
        }
    }

    private fun addLog(text: String) {
        val e = LogEntry(clock.format(Date()), text)
        _log.update { (listOf(e) + it).take(100) }
    }

    // ------------------------------------------------------------ pairing

    fun pairFromUrl(raw: String): Boolean {
        val p = Pairing.fromUrl(raw)
        if (p == null) {
            _ui.update { it.copy(error = "That is not a VYOM pairing code for a home-network TV") }
            return false
        }
        pair(p)
        return true
    }

    fun pairManual(host: String, port: String, token: String): Boolean {
        val p = Pairing.build(host.replace(" ", ""), port.trim().toIntOrNull() ?: 8765, token.replace(" ", "").lowercase())
        if (p == null) {
            _ui.update { it.copy(error = tr("Wrong IP, port or code. Enter the TV's IP, like 192.168.1.5.")) }
            return false
        }
        pair(p)
        return true
    }

    private fun pair(p: Pairing) {
        store.save(p)
        _ui.update { it.copy(pairing = p, error = null, events = Events.Unknown) }
        addLog("Paired with ${p.host}:${p.port}")
        startLoop()
    }

    fun forget() {
        loopJob?.cancel()
        eventsJob?.cancel()
        store.clear()
        _ui.value = UiState(google = GtvStore(app).host(), googleName = GtvStore(app).name())
        addLog("Pairing removed")
    }

    // ------------------------------------------------------------ connection loop with reconnect

    private fun startLoop() {
        loopJob?.cancel()
        eventsJob?.cancel()
        val p = _ui.value.pairing
        if (p == null) {
            _ui.update { it.copy(conn = Conn.Unpaired) }
            return
        }
        _ui.update { it.copy(conn = Conn.Connecting) }
        loopJob = viewModelScope.launch(Dispatchers.IO) {
            var backoff = 1000L
            var everConnected = false
            var lostNotified = false
            while (isActive) {
                val r = VyomClient.get(p, "/s")
                when {
                    r.ok -> {
                        val j = runCatching { JSONObject(r.body ?: "{}") }.getOrNull()
                        val was = _ui.value.conn
                        _ui.update {
                            it.copy(
                                conn = Conn.Connected,
                                tvInput = j?.optBoolean("service", false) ?: false,
                                tvApi = j?.optInt("api", 0) ?: 0,
                                tvVoice = j?.optInt("voice", 0) ?: 0,
                                error = null,
                            )
                        }
                        if (was != Conn.Connected) {
                            addLog(if (everConnected) "Reconnected to TV" else "Connected to TV")
                            if (lostNotified) Notifier.post(app, 1, "Vyom+", "Reconnected to your TV")
                            lostNotified = false
                            everConnected = true
                            ensureEvents(p)
                        }
                        backoff = 1000L
                        delay(2500)
                    }
                    r.code == 404 -> {
                        // VYOM answers 404 for a missing/old key
                        _ui.update { it.copy(conn = Conn.Rejected, error = tr("The code is wrong or old. Scan the QR on the TV again.")) }
                        delay(5000)
                    }
                    else -> {
                        val was = _ui.value.conn
                        _ui.update { it.copy(conn = if (everConnected) Conn.Reconnecting else Conn.Connecting) }
                        if (was == Conn.Connected) {
                            addLog("Connection lost, retrying")
                            Notifier.post(app, 1, "Vyom+", "Lost connection to your TV, retrying")
                            lostNotified = true
                        }
                        // Still silent: the router may have given the TV a new address.
                        if (backoff >= 4000L) Finder.vyom(app, p)?.let { moved ->
                            viewModelScope.launch { _ui.update { it.copy(pairing = moved) }; startLoop() }
                            return@launch
                        }
                        delay(backoff)
                        backoff = (backoff * 2).coerceAtMost(8000L)
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ TV -> phone events (needs the VYOM patch)

    private fun ensureEvents(p: Pairing) {
        if (eventsJob?.isActive == true) return
        eventsJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive && _ui.value.conn == Conn.Connected) {
                try {
                    val code = VyomClient.streamEvents(
                        p,
                        onOpen = { _ui.update { it.copy(events = Events.Live) } },
                        isActive = { isActive },
                        onData = { handleEvent(it) },
                    )
                    if (code == 404) {
                        _ui.update { it.copy(events = Events.Unsupported) }
                        return@launch
                    }
                } catch (e: Exception) {
                    // stream dropped; retry below while still connected
                }
                _ui.update { if (it.events == Events.Live) it.copy(events = Events.Unknown) else it }
                delay(2000)
            }
        }
    }

    private fun handleEvent(line: String) {
        val o = runCatching { JSONObject(line) }.getOrNull() ?: return
        when (o.optString("type")) {
            "notify" -> {
                val title = o.optString("title", "VYOM")
                val text = o.optString("text")
                addLog("TV notification: $title $text")
                Notifier.post(app, 100 + (line.hashCode() and 0xff), title, text)
            }
            "activity" -> addLog(o.optString("text"))
            "status" -> if (o.has("service")) _ui.update { it.copy(tvInput = o.optBoolean("service")) }
        }
    }

    // ------------------------------------------------------------ phone -> TV commands

    /** Returns what went wrong, or null when the TV accepted the command. */
    private fun post(p: Pairing, body: JSONObject, label: String?): String? {
        val r = VyomClient.post(p, "/e", body.toString())
        if (r.ok) {
            val j = runCatching { JSONObject(r.body ?: "{}") }.getOrNull()
            if (j != null && !j.optBoolean("ok", true)) {
                val msg = j.optString("msg", "TV refused the command")
                _ui.update { it.copy(error = msg) }
                if (label != null) addLog("$label failed: $msg")
                return msg
            } else if (label != null) {
                _ui.update { it.copy(error = null) }
                addLog(label)
            }
            return null
        }
        if (label != null) addLog("$label not sent (no connection)")
        return if (r.code == 404) "Pairing code is no longer valid" else "TV not reachable"
    }

    // Commands go one at a time, so letters arrive in the order they were typed.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val outbox = Dispatchers.IO.limitedParallelism(1)

    fun send(t: String, vararg args: Pair<String, Any>, label: String? = null) = send(TvCommand(t, args.toMap(), label ?: t))

    /** [done] receives null on success, otherwise the reason, so voice can say what happened. */
    fun send(c: TvCommand, done: (String?) -> Unit = {}) {
        val asked = System.nanoTime()
        viewModelScope.launch {
            // A button pressed long ago must not fire late, after the connection comes back.
            val problem = withContext(outbox) {
                if (System.nanoTime() - asked > 6_000_000_000L && c.t in setOf("key", "global", "vol", "media")) tr("Skipped: the TV was not answering")
                else TvLink.run(app, c)
            }
            _ui.update { it.copy(error = problem) }
            addLog(if (problem == null) c.label else "${c.label}: $problem")
            done(problem)
        }
    }

    // ------------------------------------------------------------ Google TV pairing

    private var googlePairing: GtvPairing? = null

    private var aliveJob: Job? = null

    /** While the screen is visible the Google TV connection is kept open and repaired. */
    fun keepAlive(on: Boolean) {
        aliveJob?.cancel()
        if (!on) return
        aliveJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val there = GtvStore(app).host() != null && GtvRemote.ensure(app)
                _ui.update { it.copy(googleOnline = there) }
                delay(if (there) 4000 else 6000)
            }
        }
    }

    private var pendingName = ""

    fun startGoogle(host: String, name: String = "") {
        pendingName = name
        val h = host.trim()
        if (!Pairing.isPrivateHost(h)) return showError(tr("Enter the TV's IP, like 192.168.1.5"))
        _ui.update { it.copy(busy = true, error = null, codeWanted = false) }
        viewModelScope.launch {
            val problem = withContext(Dispatchers.IO) {
                try { VyomClient.useWifi(app); googlePairing?.close(); googlePairing = GtvPairing(h).also { it.start() }; null }
                catch (e: Exception) { tr("Could not connect. Check the TV is on and on the same Wi-Fi.") }
            }
            _ui.update { it.copy(busy = false, codeWanted = problem == null, error = problem) }
        }
    }

    fun finishGoogle(code: String) {
        val pairing = googlePairing ?: return
        _ui.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val problem = withContext(Dispatchers.IO) {
                try { pairing.finish(app, code); if (pendingName.isNotBlank()) GtvStore(app).rename(pendingName); null } catch (e: Exception) { e.message ?: tr("Pairing did not work") }
            }
            _ui.update { it.copy(busy = false, codeWanted = problem != null, error = problem, google = GtvStore(app).host(), googleName = GtvStore(app).name()) }
        }
    }

    fun forgetGoogle() {
        GtvStore(app).clear()
        _ui.update { it.copy(google = null, googleName = null, codeWanted = false, error = null) }
    }

    fun cancelCode() { googlePairing?.close(); _ui.update { it.copy(codeWanted = false, error = null) } }

    fun move(dx: Float, dy: Float) = synchronized(lock) { ax += dx; ay += dy }

    fun scroll(dy: Float) = synchronized(lock) { sy += dy }

    fun typeText(s: String) = send("text", "s" to s, label = "Typed text")

    fun backspace(times: Int) = repeat(times) { send("key", "k" to "backspace", label = "Backspace") }

    fun showError(text: String) = _ui.update { it.copy(error = text) }

    fun clearError() = _ui.update { it.copy(error = null) }
}
