package com.splitswipe.app

import android.app.Application
import com.splitswipe.app.shizuku.ShizukuShell

class SplitSwipeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ShizukuShell.initialize(this)
    }
}
