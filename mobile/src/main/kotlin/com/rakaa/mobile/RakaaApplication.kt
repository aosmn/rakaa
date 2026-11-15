package com.rakaa.mobile

import android.app.Application
import com.rakaa.mobile.dnd.PhoneDnd
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class RakaaApplication : Application() {
    @Inject lateinit var dnd: PhoneDnd

    override fun onCreate() {
        super.onCreate()
        // A fresh process has no count running, so any silence left from one
        // that died (crash, force-stop) ends here. Synchronous: two binder calls.
        dnd.stop()
    }
}
