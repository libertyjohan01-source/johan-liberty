package com.johan.liberty

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

// Tile dabane par ye (nazar na aane wali) screen khulti hai, service chalu ya band karti hai
// aur turant band ho jaati hai.
class ListenToggleActivity : ComponentActivity() {
    private var asked = false

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
            proceed()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (JohanListenService.running) {
            stopService(Intent(this, JohanListenService::class.java))
            toast("Johan ne sunna band kar diya.")
            finish()
            return
        }
        proceed()
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    private fun proceed() {
        val need = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (need.isNotEmpty() && !asked) {
            asked = true
            permLauncher.launch(need.toTypedArray())
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            toast("Mic ki ijazat chahiye, isliye Johan sun nahi sakta.")
            finish()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            } catch (e: Exception) {
                // screen nahi khuli
            }
            toast("Display over other apps mein Johan Liberty ko allow karo, phir tile dobara dabao. Iske bina Johan background mein app nahi khol sakta.")
            finish()
            return
        }
        startForegroundService(Intent(this, JohanListenService::class.java))
        toast("Johan ab sun raha hai (mic chalu). Hey Johan bolo. Band karne ke liye tile dobara dabao.")
        finish()
    }
}
