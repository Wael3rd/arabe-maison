package io.github.wael3rd.arabemaison

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.wael3rd.arabemaison.reminders.RemindersStarter
import javax.inject.Inject

@HiltAndroidApp
class ArabeApp : Application() {
    @Inject lateinit var remindersStarter: RemindersStarter

    override fun onCreate() {
        super.onCreate()
        remindersStarter.start()
    }
}
