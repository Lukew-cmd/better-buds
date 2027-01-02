package com.betterbuds.app.system

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.betterbuds.app.MainActivity
import com.betterbuds.app.R
import com.betterbuds.app.core.BudsState
import com.betterbuds.app.core.Link
import com.betterbuds.app.core.label
import com.betterbuds.app.core.text
import com.betterbuds.app.protocol.NoiseMode

object Notices {
    const val STATUS_ID = 1
    private const val LOW_ID = 2
    private const val STATUS = "status"
    private const val LOW = "low"

    fun createChannels(c: Context) {
        val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel(STATUS, "Earbuds connected", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Battery and noise control while your earbuds are connected"
            setShowBadge(false)
        })
        m.createNotificationChannel(NotificationChannel(LOW, "Low battery", NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun openApp(c: Context): PendingIntent =
        PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    fun modeIntent(c: Context, mode: NoiseMode): PendingIntent =
        PendingIntent.getForegroundService(c, 10 + mode.ordinal, BudsService.intent(c, mode), PendingIntent.FLAG_IMMUTABLE)

    fun status(c: Context, s: BudsState): Notification {
        val b = NotificationCompat.Builder(c, STATUS)
            .setSmallIcon(R.drawable.ic_buds)
            .setContentIntent(openApp(c))
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (s.link != Link.Connected) return b.setContentTitle(s.name).setContentText("Connecting").build()
        b.setContentTitle("Left ${s.left.text()}   Right ${s.right.text()}   Case ${s.case.text()}")
        b.setContentText("Noise control: ${s.settings?.noise?.label ?: "–"}")
        NoiseMode.entries.filter { it != s.settings?.noise }.sortedByDescending { it != NoiseMode.Off }.take(3)
            .forEach { b.addAction(0, it.label, modeIntent(c, it)) }
        return b.build()
    }

    private fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(c: Context, s: BudsState) {
        if (allowed(c)) c.getSystemService(NotificationManager::class.java).notify(STATUS_ID, status(c, s))
    }

    /** Shown for the few seconds between the earbuds going away and the service stopping. */
    fun savingSpot(c: Context) {
        if (!allowed(c)) return
        c.getSystemService(NotificationManager::class.java).notify(
            STATUS_ID,
            NotificationCompat.Builder(c, STATUS).setSmallIcon(R.drawable.ic_buds).setContentTitle("Disconnected")
                .setContentText("Saving where your earbuds were last connected").setContentIntent(openApp(c))
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).build(),
        )
    }

    fun lowBattery(c: Context, text: String) {
        if (!allowed(c)) return
        c.getSystemService(NotificationManager::class.java).notify(
            LOW_ID,
            NotificationCompat.Builder(c, LOW).setSmallIcon(R.drawable.ic_buds).setContentTitle("Low battery")
                .setContentText(text).setContentIntent(openApp(c)).setAutoCancel(true).build(),
        )
    }
}
