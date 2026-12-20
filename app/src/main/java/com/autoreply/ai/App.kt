package com.autoreply.ai

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Cfg.init(this)
        Store.init(this)
    }
}
