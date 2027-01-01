package dev.enzim.remote

import android.app.Application
import dev.enzim.remote.connection.ConnectionManager
import com.google.android.material.color.DynamicColors

class RemoteApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        dev.enzim.remote.phone.FindPhone.restoreVolume(this)
        cacheDir.listFiles { _, name -> name.startsWith("upload-") && name.endsWith(".part") }
            ?.forEach { it.delete() }
        DynamicColors.applyToActivitiesIfAvailable(this)
        // Start connecting to paired computers before the first frame, so
        // the home screen opens already connected.
        ConnectionManager.init(this)
        // Battery reports and find-my-phone handling for the computers.
        dev.enzim.remote.phone.PhoneFeatures.get(this)
    }
}
