package com.betterbuds.app.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** What the phone lets the app know about its location. [WhileOpen] can't save with the app closed. */
enum class LocationAccess { None, WhileOpen, Always }

data class SpotState(
    /** The user's own switch. Off until they turn it on. */
    val on: Boolean = false,
    val access: LocationAccess = LocationAccess.None,
    val precise: Boolean = false,
    val phoneLocationOn: Boolean = true,
    /** Where the phone was when the earbuds were last connected. */
    val spot: Spot? = null,
    /** Where the phone is now. Only known while the app is on screen, and never saved. */
    val here: Spot? = null,
)

/**
 * Remembers where the phone was while the earbuds were last connected. The spot is kept in one file
 * that Android leaves out of backups and transfers, and is never logged.
 */
@SuppressLint("MissingPermission")
object Locator {
    private const val TAG = "Locator"
    private const val EVERY_MS = 5 * 60_000L
    private const val GIVE_UP_MS = 20_000L

    private lateinit var app: Context
    private lateinit var scope: CoroutineScope
    private val _state = MutableStateFlow(SpotState())
    val state: StateFlow<SpotState> = _state.asStateFlow()
    private var watcher: Job? = null

    /** True while the spot where the earbuds disconnected is still being measured. */
    @Volatile var finishing = false
        private set

    private val manager get() = app.getSystemService(LocationManager::class.java)

    fun init(context: Context, scope: CoroutineScope) {
        app = context.applicationContext
        this.scope = scope
        _state.value = SpotState(on = Buds.store.saveLocation, spot = Buds.store.loadSpot())
        refresh()
        watcher?.cancel()
        watcher = scope.launch {
            // Being disconnected at launch is not the earbuds going away.
            Buds.state.map { it.connected }.distinctUntilChanged().dropWhile { !it }.collectLatest { connected ->
                if (connected) while (true) {
                    save(LocationRequest.QUALITY_BALANCED_POWER_ACCURACY)
                    delay(EVERY_MS)
                } else try {
                    finishing = true
                    save(LocationRequest.QUALITY_HIGH_ACCURACY)
                } finally {
                    finishing = false
                }
            }
        }
    }

    private fun granted(permission: String) = app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Reads the permissions again, since they can change outside the app. */
    fun refresh() {
        val precise = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        val access = when {
            !precise && !granted(Manifest.permission.ACCESS_COARSE_LOCATION) -> LocationAccess.None
            granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) -> LocationAccess.Always
            else -> LocationAccess.WhileOpen
        }
        _state.update { it.copy(access = access, precise = precise, phoneLocationOn = manager?.isLocationEnabled == true) }
    }

    /** Called when the app comes on screen, when even the narrower permission is enough to save. */
    fun onShown() {
        refresh()
        if (Buds.state.value.connected) scope.launch { save(LocationRequest.QUALITY_HIGH_ACCURACY) { Buds.state.value.connected } }
    }

    /** Turning it off also deletes what was saved. */
    fun turn(on: Boolean) {
        Buds.store.saveLocation = on
        if (!on) Buds.store.saveSpot(null)
        _state.update { if (on) it.copy(on = true) else it.copy(on = false, spot = null, here = null) }
        if (on) onShown()
    }

    private suspend fun save(quality: Int, stillTrue: () -> Boolean = { true }) {
        refresh()
        if (!_state.value.on || _state.value.access == LocationAccess.None) return
        val found = measure(quality) ?: return
        if (!_state.value.on || !stillTrue()) return
        val next = _state.value.spot?.orBetter(found) ?: found
        _state.update { it.copy(spot = next) }
        Buds.store.saveSpot(next)
    }

    private fun provider(): String? = listOfNotNull(
        LocationManager.FUSED_PROVIDER,
        LocationManager.GPS_PROVIDER.takeIf { _state.value.precise },
        LocationManager.NETWORK_PROVIDER,
    ).firstOrNull { manager.hasProvider(it) && manager.isProviderEnabled(it) }

    private suspend fun measure(quality: Int): Spot? = suspendCancellableCoroutine { wait ->
        val stop = CancellationSignal()
        wait.invokeOnCancellation { stop.cancel() }
        try {
            val from = provider()
            if (from == null) wait.resume(null)
            else manager.getCurrentLocation(
                from, LocationRequest.Builder(0).setQuality(quality).setDurationMillis(GIVE_UP_MS).build(),
                stop, app.mainExecutor,
            ) { if (wait.isActive) wait.resume(it?.toSpot()) }
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission was taken away")
            wait.resume(null)
        }
    }

    private fun Location.toSpot() = Spot(
        latitude, longitude, if (hasAccuracy()) accuracy else 100f,
        System.currentTimeMillis() - (SystemClock.elapsedRealtime() - elapsedRealtimeNanos / 1_000_000).coerceAtLeast(0),
    )

    /** Follows the phone so the app can say how far away the spot is. Returns how to stop. */
    fun follow(): () -> Unit {
        val listener = LocationListener { l -> _state.update { it.copy(here = l.toSpot()) } }
        try {
            provider()?.let {
                manager.requestLocationUpdates(
                    it, LocationRequest.Builder(5_000).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build(), app.mainExecutor, listener,
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission was taken away")
        }
        return {
            manager.removeUpdates(listener)
            _state.update { it.copy(here = null) }
        }
    }

    /** Lets screenshots and tests show a state without a location. */
    internal fun preview(s: SpotState) { _state.value = s }
}
