package com.betterbuds.app

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.Problem
import com.betterbuds.app.system.BudsService
import com.betterbuds.app.system.ConnectionReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class LaunchTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Test fun opensAndAsksForPermission() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val asked = shadowOf(activity).lastRequestedPermission
        assertTrue(Manifest.permission.BLUETOOTH_CONNECT in asked.requestedPermissions)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test fun startsByItselfWhenTheEarbudsConnect() {
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        val adapter = app.getSystemService(BluetoothManager::class.java).adapter
        fun arrive(address: String, name: String): Intent? {
            val d = adapter.getRemoteDevice(address).also { shadowOf(it).setName(name) }
            ConnectionReceiver().onReceive(app, Intent(BluetoothDevice.ACTION_ACL_CONNECTED).putExtra(BluetoothDevice.EXTRA_DEVICE, d))
            return shadowOf(app).nextStartedService
        }
        assertNull(arrive("00:11:22:33:44:01", "Car"))
        assertNotNull(arrive("00:11:22:33:44:02", "Galaxy Buds3 Pro (A1B2)"))
    }

    @Test fun serviceStopsWhenThereIsNothingToConnectTo() {
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(app.getSystemService(BluetoothManager::class.java).adapter).setState(BluetoothAdapter.STATE_ON)
        val service = Robolectric.buildService(BudsService::class.java, BudsService.intent(app)).create().startCommand(0, 1).get()
        val end = System.currentTimeMillis() + 5000
        while (!shadowOf(service).isStoppedBySelf && System.currentTimeMillis() < end) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); Thread.sleep(10)
        }
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertEquals(Problem.NotPaired, Buds.state.value.problem)
    }
}
