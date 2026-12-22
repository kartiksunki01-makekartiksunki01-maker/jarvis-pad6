package com.jarvis.pad6

import android.app.Application

class JarvisApp : Application() {
    lateinit var container: JarvisContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = JarvisContainer(this)
    }
}
