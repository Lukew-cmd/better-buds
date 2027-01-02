package com.betterbuds.app.system

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.Link
import com.betterbuds.app.core.Locator
import com.betterbuds.app.protocol.NoiseMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Holds the connection open while the earbuds are in use, and stops itself when they are not. */
class BudsService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var watcher: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(Notices.STATUS_ID, Notices.status(this, Buds.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } catch (e: RuntimeException) {
            Log.w("BudsService", "Not allowed to run in the foreground", e)
            stopSelf()
            return START_NOT_STICKY
        }
        val mode = intent?.getStringExtra(EXTRA_MODE)?.let(NoiseMode::valueOf)
        if (mode != null && Buds.state.value.connected) Buds.noise(mode) else Buds.connect()
        watcher?.cancel()
        watcher = scope.launch {
            Buds.state.collectLatest {
                if (it.link == Link.Disconnected) {
                    // Between retries the link is down but the work is not finished.
                    // Staying up also lets the phone measure where the earbuds were left.
                    do {
                        delay(500)
                        if (Locator.finishing && !Buds.busy) Notices.savingSpot(this@BudsService)
                    } while (Buds.busy || Locator.finishing)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else Notices.show(this@BudsService, it)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        Buds.disconnect()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MODE = "mode"

        fun intent(context: Context, mode: NoiseMode? = null) =
            Intent(context, BudsService::class.java).apply { mode?.let { action = it.name; putExtra(EXTRA_MODE, it.name) } }

        fun start(context: Context) {
            if (!Buds.hasPermission(context)) return
            try {
                context.startForegroundService(intent(context))
            } catch (e: IllegalStateException) {
                Log.w("BudsService", "Android refused a background start", e)
            }
        }
    }
}
