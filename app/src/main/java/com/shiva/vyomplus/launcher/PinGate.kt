package com.shiva.vyomplus.launcher

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import com.shiva.vyomplus.ui.VyomPlusTheme

/** A transparent screen that shows the Vyom+ PIN, then opens a locked app that was tapped on the lock screen. */
class PinGateActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = intent.getStringExtra(APP)
        val key = intent.getStringExtra(KEY)
        val then = waiting
        if (app == null) { finish(); return }
        val name = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(realPackage(app), 0)).toString() }
        catch (e: Exception) { "Locked app" }
        setContent {
            VyomPlusTheme {
                PinPrompt(name, onDismiss = { waiting = null; finish() }) {
                    waiting = null
                    UnlockActivity.openNow(this, key, then)
                    finish()
                }
            }
        }
    }

    companion object {
        private const val APP = "locked"
        private const val KEY = "key"
        private var waiting: PendingIntent? = null

        fun start(ctx: Context, app: String, key: String?, then: PendingIntent?) {
            waiting = then
            ctx.startActivity(Intent(ctx, PinGateActivity::class.java).putExtra(APP, app).putExtra(KEY, key).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
