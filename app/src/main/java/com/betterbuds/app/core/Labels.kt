package com.betterbuds.app.core

import android.content.Context
import android.text.format.DateFormat
import com.betterbuds.app.protocol.NoiseMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date

val NoiseMode.label get() = when (this) {
    NoiseMode.Off -> "Off"
    NoiseMode.Ambient -> "Ambient"
    NoiseMode.Adaptive -> "Adaptive"
    NoiseMode.Anc -> "ANC"
}

/** A clock time that stays true on a widget nobody redraws: "2:05 PM", or "Tue 2:05 PM" on other days. */
fun clockTime(context: Context, at: Long): String {
    val time = DateFormat.getTimeFormat(context).format(Date(at))
    val daysAgo = ChronoUnit.DAYS.between(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate(), LocalDate.now())
    return when {
        daysAgo == 0L -> time
        daysAgo in 1..6 -> "${DateFormat.format("EEE", at)} $time"
        else -> DateFormat.format("d MMM", at).toString()
    }
}

fun Battery.text() = percent?.let { "$it%" } ?: "–"
