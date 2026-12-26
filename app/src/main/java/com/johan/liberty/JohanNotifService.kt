package com.johan.liberty

import android.service.notification.NotificationListenerService

// Ye service kuch save nahi karti. Sirf tab active notifications dikhati hai
// jab aap khud "notifications padho" bolte ho aur haan kehte ho.
class JohanNotifService : NotificationListenerService() {
    override fun onListenerConnected() {
        instance = this
    }

    override fun onListenerDisconnected() {
        instance = null
    }

    companion object {
        @Volatile
        var instance: JohanNotifService? = null
    }
}
