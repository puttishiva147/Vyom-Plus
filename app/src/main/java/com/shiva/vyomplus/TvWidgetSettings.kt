package com.shiva.vyomplus

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*

/** Opens when the TV remote widget is added, and again from "Configure" in its menu. */
class TvWidgetSettings : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val saved = TvWidget.prefs(this)
        // Draw at once, so the buttons work even if this screen is left without choosing anything.
        TvWidget.refresh(this, id)
        setContent {
            VyomPlusTheme {
                Column(
                    Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding()
                        .verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Mono("TV REMOTE WIDGET", Vx.Ivory, 16, 3f)
                    @Composable
                    fun choose(title: String, name: String, initial: Int, options: List<Pair<String, Int>>) {
                        var value by remember { mutableStateOf(saved.getInt("$name$id", initial)) }
                        Mono(title, Vx.Dim, 11)
                        options.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { (label, v) ->
                                    VxButton(label, Modifier.weight(1f), active = value == v) {
                                        value = v
                                        saved.edit().putInt("$name$id", v).apply()
                                        TvWidget.refresh(this@TvWidgetSettings, id)
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    choose("BUTTONS", "layout", 0, listOf("By size" to 0, "One row" to 1, "Arrows" to 2, "Everything" to 3))
                    choose("COLOUR", "look", 0, listOf("Dark" to 0, "Light" to 1, "Orange keys" to 2, "Glass keys" to 3))
                    choose("BACKGROUND", "solid", 100, listOf("Solid" to 100, "Soft" to 70, "Faint" to 35, "None" to 0))
                    choose("LABEL SIZE", "text", 1, listOf("Small" to 0, "Medium" to 1, "Large" to 2))
                    Mono("To change the size: hold the widget, choose Resize, and drag.", Vx.Dim, 11)
                    VxButton("DONE", Modifier.fillMaxWidth(), accent = true) {
                        TvWidget.refresh(this@TvWidgetSettings, id)
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                        finish()
                    }
                }
            }
        }
    }
}
