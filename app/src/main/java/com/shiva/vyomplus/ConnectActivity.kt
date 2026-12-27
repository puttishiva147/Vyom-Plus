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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*

private enum class Tab(val label: String, val icon: String) { Remote("Remote", "remote"), Voice("Voice", "mic"), Keys("Keyboard", "keys"), Pair("TV", "tv") }

class ConnectActivity : ComponentActivity() {
    private val vm: VyomViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val voice = intent.getBooleanExtra(VOICE, false)
        setContent { VyomPlusTheme { Root(vm, voice) } }
    }

    override fun onStart() { super.onStart(); vm.keepAlive(true) }
    override fun onStop() { vm.keepAlive(false); super.onStop() }

    companion object { const val VOICE = "voice" }
}

@Composable
private fun Root(vm: VyomViewModel, voice: Boolean) {
    val ui by vm.ui.collectAsState()
    var tab by remember { mutableStateOf(if (ui.pairing == null && ui.google == null) Tab.Pair else if (voice) Tab.Voice else Tab.Remote) }

    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) }

    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().imePadding()) {
        val on = if (ui.google != null) ui.googleOnline else ui.conn == Conn.Connected
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val act = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
            Box(Modifier.size(44.dp).clip(CircleShape).clickable { act?.finish() }, contentAlignment = Alignment.Center) { Ico("back") }
            Column(Modifier.weight(1f).padding(start = 6.dp).clickable { tab = Tab.Pair }) {
                Say(ui.googleName ?: if (ui.google != null) "Google TV" else "TV Remote", 19, bold = true, lines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (on) Color(0xFF3DDC84) else Vx.Ember))
                    Spacer(Modifier.width(6.dp))
                    Say(if (ui.google == null) connLabel(ui.conn) else if (ui.googleOnline) tr("Connected") else tr("Connecting…"), 12, Vx.Dim)
                }
            }
        }
        val problem = when {
            tab == Tab.Pair -> null
            // A Google TV needs nothing from the VYOM app, so only a failed command is reported.
            ui.google != null -> ui.error
            ui.pairing == null -> tr("No TV connected. Open the TV tab below.")
            ui.conn == Conn.Rejected -> tr("The TV rejected the code. Scan the QR again in the TV tab.")
            ui.conn != Conn.Connected -> tr("The TV is not answering. Check it is on and on the same Wi-Fi.")
            !ui.tvInput -> tr("For all buttons, connect your Google TV in the TV tab.")
            else -> ui.error
        }
        problem?.let {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)).background(Vx.Panel).clickable { tab = Tab.Pair }.padding(12.dp)) { Say(it, 13, Vx.Ember) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                Tab.Remote -> RemoteScreen(vm) { tab = Tab.Voice }
                Tab.Keys -> KeysScreen(vm)
                Tab.Voice -> VoiceScreen(vm)
                Tab.Pair -> PairScreen(vm)
            }
        }
        Row(Modifier.fillMaxWidth().background(Vx.Panel).padding(vertical = 6.dp)) {
            Tab.values().forEach { t ->
                Column(Modifier.weight(1f).clickable { tab = t }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.clip(CircleShape).background(if (t == tab) Vx.Ember.copy(alpha = .22f) else Color.Transparent).padding(horizontal = 18.dp, vertical = 4.dp)) {
                        Ico(t.icon, if (t == tab) Vx.Ember else Vx.Dim, 22.dp)
                    }
                    Say(tr(t.label), 11, if (t == tab) Vx.Ivory else Vx.Dim)
                }
            }
        }
    }
}
