package com.redwrite.paradox

import android.app.Application
import com.redwrite.paradox.debug.DebugLogger

class ParadoxApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DebugLogger.init(this)
        DebugLogger.i("App", "ParadoxApp Starting")
    }
}