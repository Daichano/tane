package com.daichano.tane

import android.app.Application
import com.daichano.tane.core.AppLog
import com.daichano.tane.core.CrashReporter
import com.daichano.tane.data.TaskRepo

class TaneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        CrashReporter.baselineIfFirstRun(this)
        AppLog.i("App", "start ${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_SHA})")
        TaskRepo.init(this)
    }
}
