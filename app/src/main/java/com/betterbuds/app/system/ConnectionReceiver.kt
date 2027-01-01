package com.betterbuds.app.system

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import com.betterbuds.app.core.Buds

/** Starts the connection when the phone connects to the earbuds, so the app never needs opening. */
class ConnectionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED || !Buds.hasPermission(context)) return
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        if (Buds.isBuds3Pro(device)) BudsService.start(context)
    }
}
