package home.brimley.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import home.brimley.BrimleyApplication

// PackageInstaller reports how a self-update went here.
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as BrimleyApplication).updater.onStatus(intent)
    }
}
