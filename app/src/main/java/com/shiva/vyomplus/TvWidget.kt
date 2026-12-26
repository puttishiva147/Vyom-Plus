package com.shiva.vyomplus

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.shiva.vyomplus.net.PairingStore
import com.shiva.vyomplus.net.VyomClient
import org.json.JSONObject

/** The TV remote on the home screen. What it shows follows the size it is dragged to and its own settings. */
class TvWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ids.forEach { draw(context, manager, it) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) = draw(context, manager, id)

    override fun onDeleted(context: Context, ids: IntArray) {
        val edit = prefs(context).edit()
        ids.forEach { id -> listOf("layout", "look", "solid", "text").forEach { edit.remove("$it$id") } }
        edit.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PRESS) return super.onReceive(context, intent)
        val name = intent.getStringExtra(KEY) ?: return
        val body = command(name) ?: return
        val app = context.applicationContext
        val result = goAsync()
        Thread {
            val pairing = PairingStore(app).load()
            val problem = if (pairing == null) "No TV is paired yet. Open TV Connect." else {
                VyomClient.useWifi(app)
                val answer = VyomClient.post(pairing, "/e", body.toString())
                val said = runCatching { JSONObject(answer.body ?: "{}") }.getOrNull()
                when {
                    !answer.ok -> "TV not reachable"
                    said?.optBoolean("ok", true) == false -> said.optString("msg", "The TV refused that")
                    else -> null
                }
            }
            if (problem != null) Handler(Looper.getMainLooper()).post { Toast.makeText(app, problem, Toast.LENGTH_SHORT).show() }
            result.finish()
        }.start()
    }

    companion object {
        private const val PRESS = "com.shiva.vyomplus.TV_KEY"
        private const val KEY = "key"

        fun prefs(context: Context) = context.getSharedPreferences("tv_widget", Context.MODE_PRIVATE)

        private val buttons = mapOf(
            R.id.k_back to "back", R.id.k_up to "up", R.id.k_home to "home",
            R.id.k_left to "left", R.id.k_ok to "ok", R.id.k_right to "right",
            R.id.k_play to "play", R.id.k_down to "down", R.id.k_voice to "voice",
            R.id.k_voldown to "voldown", R.id.k_mute to "mute", R.id.k_volup to "volup", R.id.k_off to "off",
            R.id.k_bback to "back", R.id.k_bhome to "home", R.id.k_bvoldown to "voldown", R.id.k_bvolup to "volup", R.id.k_bvoice to "voice",
        )

        private fun command(name: String): JSONObject? {
            fun json(t: String, k: String? = null, v: String? = null) = JSONObject().put("t", t).also { if (k != null) it.put(k, v) }
            return when (name) {
                "back", "home" -> json("global", "a", name)
                "up", "down", "left", "right", "ok" -> json("key", "k", name)
                "play" -> json("media", "a", "toggle")
                "voldown" -> json("vol", "d", "down")
                "volup" -> json("vol", "d", "up")
                "mute" -> json("vol", "d", "mute")
                "off" -> json("off")
                else -> null
            }
        }

        fun refresh(context: Context, id: Int) = draw(context, AppWidgetManager.getInstance(context), id)

        private fun draw(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_tv)
            val saved = prefs(context)
            val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)
            // 0 follows the size, 1 one row of buttons, 2 arrows, 3 everything.
            var layout = saved.getInt("layout$id", 0)
            if (layout == 0) layout = if (height < 110) 1 else if (height < 190) 2 else 3
            views.setViewVisibility(R.id.row_bar, if (layout == 1) View.VISIBLE else View.GONE)
            listOf(R.id.row_top, R.id.row_mid, R.id.row_low).forEach { views.setViewVisibility(it, if (layout == 1) View.GONE else View.VISIBLE) }
            views.setViewVisibility(R.id.row_vol, if (layout == 3) View.VISIBLE else View.GONE)

            val look = saved.getInt("look$id", 0)
            val light = look == 1
            views.setImageViewResource(R.id.back_panel, if (light) R.drawable.tv_panel_light else R.drawable.tv_panel_dark)
            views.setInt(R.id.back_panel, "setImageAlpha", saved.getInt("solid$id", 100) * 255 / 100)
            val keyBack = when (look) { 1 -> R.drawable.tv_key_light; 2 -> R.drawable.tv_key_accent; 3 -> R.drawable.tv_key_clear; else -> R.drawable.tv_key_dark }
            val size = floatArrayOf(13f, 16f, 21f)[saved.getInt("text$id", 1).coerceIn(0, 2)]
            buttons.forEach { (view, name) ->
                views.setInt(view, "setBackgroundResource", keyBack)
                views.setTextColor(view, if (light) 0xFF141416.toInt() else 0xFFF2EFE8.toInt())
                views.setTextViewTextSize(view, android.util.TypedValue.COMPLEX_UNIT_SP, size)
                views.setOnClickPendingIntent(view, press(context, id, name))
            }
            manager.updateAppWidget(id, views)
        }

        private fun press(context: Context, id: Int, name: String): PendingIntent {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val data = Uri.parse("vyomtv://$id/$name")
            return if (name == "voice") PendingIntent.getActivity(
                context, 0,
                Intent(context, ConnectActivity::class.java).setData(data).putExtra(ConnectActivity.VOICE, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                flags,
            ) else PendingIntent.getBroadcast(
                context, 0, Intent(PRESS).setComponent(ComponentName(context, TvWidget::class.java)).setData(data).putExtra(KEY, name), flags,
            )
        }
    }
}
