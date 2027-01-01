package com.betterbuds.app.system

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.util.SizeF
import android.widget.RemoteViews
import com.betterbuds.app.R
import com.betterbuds.app.core.Battery
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.BudsState
import com.betterbuds.app.core.Link
import com.betterbuds.app.core.clockTime
import com.betterbuds.app.core.label
import com.betterbuds.app.core.text
import com.betterbuds.app.protocol.NoiseMode

/** Battery and noise control on the home screen. Keeps the last known levels while disconnected. */
class BudsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        manager.updateAppWidget(ids, views(context, Buds.state.value))

    companion object {
        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c) ?: return
            val ids = m.getAppWidgetIds(ComponentName(c, BudsWidget::class.java))
            if (ids.isNotEmpty()) m.updateAppWidget(ids, views(c, Buds.state.value))
        }

        fun views(c: Context, s: BudsState) = RemoteViews(
            mapOf(
                SizeF(100f, 40f) to layout(c, s, R.layout.widget_small),
                SizeF(280f, 40f) to layout(c, s, R.layout.widget_row),
                SizeF(200f, 130f) to layout(c, s, R.layout.widget_full),
            ),
        )

        fun layout(c: Context, s: BudsState, id: Int) = RemoteViews(c.packageName, id).apply {
            setOnClickPendingIntent(android.R.id.background, Notices.openApp(c))
            when (id) {
                R.layout.widget_row -> {
                    setTextViewText(R.id.status, when (s.link) {
                        Link.Connected -> s.settings?.noise?.label ?: "Connected"
                        Link.Connecting -> "Connecting"
                        Link.Disconnected -> "Disconnected"
                    })
                    setTextViewText(R.id.levels, levels(c, s))
                    setContentDescription(R.id.levels, describe(s))
                }
                else -> {
                    setTextViewText(R.id.status, statusLine(c, s, short = id == R.layout.widget_small))
                    for ((text, bar, b) in listOf(
                        Triple(R.id.left, R.id.left_bar, s.left),
                        Triple(R.id.right, R.id.right_bar, s.right),
                        Triple(R.id.case_, R.id.case_bar, s.case),
                    )) {
                        setTextViewText(text, b.text())
                        setColor(text, "setTextColor", if (b.live) R.color.w_text else R.color.w_dim)
                        setProgressBar(bar, 100, b.percent ?: 0, false)
                        setFloat(bar, "setAlpha", if (b.live) 1f else 0.5f)
                    }
                }
            }
            if (id != R.layout.widget_small) buttons(c, s)
        }

        private fun RemoteViews.buttons(c: Context, s: BudsState) {
            for ((id, mode) in listOf(
                R.id.off to NoiseMode.Off, R.id.ambient to NoiseMode.Ambient,
                R.id.adaptive to NoiseMode.Adaptive, R.id.anc to NoiseMode.Anc,
            )) {
                val on = s.connected && s.settings?.noise == mode
                setInt(id, "setBackgroundResource", if (on) R.drawable.w_btn_on else R.drawable.w_btn)
                setColor(id, "setColorFilter", if (on) R.color.w_icon_on else R.color.w_icon)
                setFloat(id, "setAlpha", if (s.connected) 1f else 0.45f)
                // Without the permission the service could not start, so open the app to ask for it.
                setOnClickPendingIntent(id, if (Buds.hasPermission(c)) Notices.modeIntent(c, mode) else Notices.openApp(c))
            }
        }

        private fun levels(c: Context, s: BudsState) = SpannableStringBuilder().apply {
            for ((name, color, b) in listOf(
                Triple("L", R.color.w_left, s.left), Triple("R", R.color.w_right, s.right), Triple("C", R.color.w_dim, s.case),
            )) {
                if (isNotEmpty()) append("  ")
                append(name, ForegroundColorSpan(c.getColor(color)), 0)
                append("\u00A0${b.percent ?: "–"}")
            }
        }

        private fun describe(s: BudsState): String {
            fun one(n: String, b: Battery) = "$n ${b.percent?.let { "$it percent" } ?: "unknown"}"
            return listOf(one("Left", s.left), one("Right", s.right), one("Case", s.case)).joinToString() +
                if (s.connected) "" else ", last known"
        }

        fun statusLine(c: Context, s: BudsState, short: Boolean = false): String = when (s.link) {
            Link.Connected -> if (short) "Connected" else "${s.name}, connected"
            Link.Connecting -> "Connecting"
            Link.Disconnected -> s.lastSeen?.takeUnless { short }?.let { "Disconnected, last seen ${clockTime(c, it)}" } ?: "Disconnected"
        }
    }
}
