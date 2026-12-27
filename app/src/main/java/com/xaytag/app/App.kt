package com.xaytag.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.xaytag.app.data.Store

class App : Application(), Application.ActivityLifecycleCallbacks {
    lateinit var store: Store private set
    private var visible = 0

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) { visible++ }
    override fun onActivityStopped(activity: Activity) {
        visible--
        if (visible <= 0 && !activity.isChangingConfigurations) store.backup()
    }

    override fun onActivityCreated(activity: Activity, state: Bundle?) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, out: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
