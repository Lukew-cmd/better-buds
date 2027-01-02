package com.betterbuds.app

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.BudsState
import com.betterbuds.app.core.Link
import com.betterbuds.app.core.Locator
import com.betterbuds.app.core.Spot
import com.betterbuds.app.core.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** Runs the real location code with a stand-in for the phone's location. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class LocatorTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val manager get() = app.getSystemService(LocationManager::class.java)
    private val file get() = File(app.noBackupFilesDir, "spot.csv")
    private val live = BudsState(link = Link.Connected)

    @Before fun phone() {
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    private fun allow(always: Boolean = true) {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (always) shadowOf(app).grantPermissions(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }

    private fun phoneAt(lat: Double, lng: Double) {
        ShadowLooper.idleMainLooper()
        shadowOf(manager).simulateLocation(
            Location(LocationManager.GPS_PROVIDER).apply {
                latitude = lat; longitude = lng; accuracy = 8f
                time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            },
        )
        ShadowLooper.idleMainLooper()
    }

    private fun link(s: BudsState) { Buds.preview(s); ShadowLooper.idleMainLooper() }
    private val saved: Spot? get() = Locator.state.value.spot

    @Test fun savesWhereTheEarbudsWereWhenTheyWentAway() {
        allow()
        Locator.turn(true)
        link(live)
        phoneAt(10.0, 20.0)
        assertEquals(10.0, saved!!.lat, 0.0)
        // Moved on while still connected, then the earbuds stay behind. Android reuses readings under 30 seconds old.
        ShadowLooper.idleMainLooper(60, TimeUnit.SECONDS)
        link(BudsState())
        assertTrue(Locator.finishing)
        phoneAt(11.0, 21.0)
        assertEquals(11.0, saved!!.lat, 0.0)
        assertFalse(Locator.finishing)
        // The phone moves on without them.
        ShadowLooper.idleMainLooper(40, TimeUnit.SECONDS)
        phoneAt(12.0, 22.0)
        assertEquals(11.0, saved!!.lat, 0.0)
        // A fresh start still knows it, from the folder Android leaves out of backups.
        assertEquals(saved, Store(app).loadSpot())
        assertTrue(file.exists())
    }

    @Test fun updatesWhileConnected() {
        allow()
        Locator.turn(true)
        link(live)
        phoneAt(10.0, 20.0)
        ShadowLooper.idleMainLooper(305, TimeUnit.SECONDS)
        phoneAt(10.5, 20.5)
        assertEquals(10.5, saved!!.lat, 0.0)
    }

    @Test fun keepsTheOldSpotWhenTheNewOneCannotBeFound() {
        allow()
        Locator.turn(true)
        link(live)
        phoneAt(10.0, 20.0)
        link(BudsState())
        ShadowLooper.idleMainLooper(60, TimeUnit.SECONDS)
        assertEquals(10.0, saved!!.lat, 0.0)
        assertFalse(Locator.finishing)
    }

    @Test fun savesNothingUntilTurnedOn() {
        allow()
        link(live)
        phoneAt(10.0, 20.0)
        link(BudsState())
        phoneAt(10.0, 20.0)
        assertNull(saved)
        assertFalse(file.exists())
    }

    @Test fun savesNothingWithoutPermission() {
        Locator.turn(true)
        link(live)
        phoneAt(10.0, 20.0)
        assertNull(saved)
        link(BudsState())
        assertFalse(Locator.finishing)
    }

    @Test fun turningOffDeletesTheSpot() {
        allow()
        Locator.turn(true)
        link(live)
        phoneAt(10.0, 20.0)
        assertTrue(file.exists())
        Locator.turn(false)
        assertNull(saved)
        assertFalse(file.exists())
    }

    @Test fun cannotUseTheInternet() {
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!
        assertFalse(Manifest.permission.INTERNET in asked)
    }
}
