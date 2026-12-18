package com.kscor.cabinesuivi.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.kscor.cabinesuivi.CabineEventBus

class CabineForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        CabineEventBus.init(this)
        startForeground(1, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, buildNotification())
        // START_STICKY : si Android le tue, il le relance tout seul
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val channelId = "cabine_veille"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Cabine en veille",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Cabine en veille")
            .setContentText("En train de travailler même appli fermée")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
