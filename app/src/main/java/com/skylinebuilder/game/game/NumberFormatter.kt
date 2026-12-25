package com.skylinebuilder.game.game

import kotlin.math.abs
import kotlin.math.floor

object NumberFormatter {
    private val suffixes = arrayOf("", "K", "M", "B", "T", "Qa", "Qi", "Sx", "Sp")

    fun formatMoney(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        val negative = safe < 0.0
        val amount = abs(safe)
        val formatted = formatCompact(amount)
        return if (negative) "-$$formatted" else "$$formatted"
    }

    fun formatRate(value: Double): String = "${formatMoney(value)}/s"

    fun formatCompact(value: Double): String {
        if (value < 1_000.0) {
            return if (value < 10.0 && value % 1.0 != 0.0) {
                String.format(java.util.Locale.US, "%.1f", value)
            } else {
                floor(value).toLong().toString()
            }
        }
        var scaled = value
        var index = 0
        while (scaled >= 1_000.0 && index < suffixes.lastIndex) {
            scaled /= 1_000.0
            index++
        }
        return when {
            scaled >= 100.0 -> String.format(java.util.Locale.US, "%.0f%s", scaled, suffixes[index])
            scaled >= 10.0 -> String.format(java.util.Locale.US, "%.1f%s", scaled, suffixes[index])
            else -> String.format(java.util.Locale.US, "%.2f%s", scaled, suffixes[index])
        }
    }

    fun formatDuration(seconds: Double): String {
        val totalSec = seconds.coerceAtLeast(0.0).toLong()
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val secs = totalSec % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${secs}s"
            else -> "${secs}s"
        }
    }
}
