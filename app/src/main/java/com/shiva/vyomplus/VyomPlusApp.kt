package com.shiva.vyomplus

import android.app.Application

class VyomPlusApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Health.watch(this)
        Lang.load(this)
        VoiceCommands.wakeName = WakeService.name(this)
        Notifier.ensureChannel(this)
        com.shiva.vyomplus.launcher.LP.init(this)
        com.shiva.vyomplus.launcher.Cloning.onAppStart(this)
        runCatching { TvWidget.refreshAll(this) }
    }
}
