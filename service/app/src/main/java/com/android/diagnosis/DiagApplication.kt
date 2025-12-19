package com.android.diagnosis

import android.app.Application

class DiagApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        val factoryDaemon = DiagDaemon(applicationContext)
        factoryDaemon.start()
    }
}