package com.shiva.vyomplus

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*

private enum class Tab(val label: String) { Remote("REMOTE"), Keys("KEYS"), Voice("VOICE"), Pair("PAIR") }

class ConnectActivity : ComponentActivity() {
    private val vm: VyomViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val voice = intent.getBooleanExtra(VOICE, false)
        setContent { VyomPlusTheme { Root(vm, voice) } }
    }

    companion object { const val VOICE = "voice" }
}

@Composable
private fun Root(vm: VyomViewModel, voice: Boolean) {
    val ui by vm.ui.collectAsState()
    var tab by remember { mutableStateOf(if (ui.pairing == null && ui.google == null) Tab.Pair else if (voice) Tab.Voice else Tab.Remote) }

    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) }

    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val act = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
            Box(Modifier.clickable { act?.finish() }) { DotLogo(30) }
            Spacer(Modifier.width(10.dp))
            Mono("VYOM+", Vx.Ivory, 16, 4f)
            Spacer(Modifier.weight(1f))
            val on = ui.google != null || ui.conn == Conn.Connected
            Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (on) Color(0xFF3DDC84) else Vx.Ember))
            Spacer(Modifier.width(6.dp))
            Mono(if (ui.google != null) "GOOGLE TV" else connLabel(ui.conn), if (on) Vx.Ivory else Vx.Ember, 11, 1.5f)
        }
        val problem = when {
            tab == Tab.Pair -> null
            // A Google TV needs nothing from the VYOM app, so only a failed command is reported.
            ui.google != null -> ui.error
            ui.pairing == null -> "TV juda nahi hai. PAIR tab kholo."
            ui.conn == Conn.Rejected -> "TV ne code mana kar diya. PAIR tab mein QR dobara scan karo."
            ui.conn != Conn.Connected -> "TV nahi mil raha. TV on ho aur dono same Wi-Fi par hon. (${ui.pairing?.host})"
            !ui.tvInput -> "Vyom app se arrows nahi chalenge. PAIR tab mein \"Google TV Remote\" jodo, sab button chalenge."
            else -> ui.error
        }
        problem?.let { Box(Modifier.fillMaxWidth().background(Vx.Panel).padding(horizontal = 14.dp, vertical = 10.dp)) { Mono(it, Vx.Ember, 12) } }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                Tab.Remote -> RemoteScreen(vm) { tab = Tab.Voice }
                Tab.Keys -> KeysScreen(vm)
                Tab.Voice -> VoiceScreen(vm, listenNow = voice)
                Tab.Pair -> PairScreen(vm)
            }
        }
        Row(Modifier.fillMaxWidth().background(Vx.Panel).border(1.dp, Vx.Edge)) {
            Tab.values().forEach { t ->
                Box(
                    Modifier.weight(1f).clickable { tab = t }.padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { Mono(t.label, if (t == tab) Vx.Ember else Vx.Dim, 10, 1.5f) }
            }
        }
    }
}
