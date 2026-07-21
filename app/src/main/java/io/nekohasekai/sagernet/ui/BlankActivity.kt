package io.nekohasekai.sagernet.ui

import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import io.nekohasekai.sagernet.utils.CrashHandler
import moe.matsuri.nb4a.utils.SendLog

class BlankActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // process crash log — dump already written by CrashHandler; offer share sheet
        intent?.getStringExtra("sendLog")?.apply {
            val latest = CrashHandler.latestCrashFile()
            if (latest != null) {
                Log.e("BlankActivity", "Crash dump available: ${latest.absolutePath}")
            }
            try {
                SendLog.sendLog(this@BlankActivity, this)
            } catch (e: Exception) {
                Log.e("BlankActivity", "sendLog failed; crash dump still on disk", e)
            }
        }

        finish()
    }

}