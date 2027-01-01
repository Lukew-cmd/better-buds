package com.betterbuds.app.core

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class EqProfile(val name: String, val bands: List<Int>)

/** Everything remembered between launches. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("buds", Context.MODE_PRIVATE)
    private val historyFile = File(context.filesDir, "history.csv")

    var address: String?
        get() = prefs.getString("address", null)
        set(v) = prefs.edit { putString("address", v) }

    var lowAlert: Int
        get() = prefs.getInt("lowAlert", 20)
        set(v) = prefs.edit { putInt("lowAlert", v) }

    /** Name of the custom profile to send again on each connection, or null for a built-in preset. */
    var activeProfile: String?
        get() = prefs.getString("activeProfile", null)
        set(v) = prefs.edit { putString("activeProfile", v) }

    fun loadState(): BudsState {
        fun battery(k: String) = Battery(prefs.getInt("$k.percent", -1).takeIf { it > 0 }, prefs.getLong("$k.at", 0))
        return BudsState(
            name = prefs.getString("name", null) ?: "Buds3 Pro",
            left = battery("left"), right = battery("right"), case = battery("case"),
        )
    }

    fun saveState(s: BudsState) = prefs.edit {
        putString("name", s.name)
        for ((k, b) in listOf("left" to s.left, "right" to s.right, "case" to s.case)) {
            putInt("$k.percent", b.percent ?: -1)
            putLong("$k.at", b.at)
        }
    }

    var profiles: List<EqProfile>
        get() {
            val raw = prefs.getString("profiles", null) ?: return DEFAULT_PROFILES
            val a = JSONArray(raw)
            return List(a.length()) { i ->
                val o = a.getJSONObject(i)
                val b = o.getJSONArray("bands")
                EqProfile(o.getString("name"), List(9) { b.getInt(it) })
            }
        }
        set(v) = prefs.edit {
            putString("profiles", JSONArray(v.map { JSONObject().put("name", it.name).put("bands", JSONArray(it.bands)) }).toString())
        }

    fun loadHistory(): List<Sample> = if (historyFile.exists()) History.decode(historyFile.readText()) else emptyList()
    fun saveHistory(list: List<Sample>) = historyFile.writeText(History.encode(list))

    companion object {
        val DEFAULT_PROFILES = listOf(EqProfile("My sound", List(9) { 0 }))
    }
}
