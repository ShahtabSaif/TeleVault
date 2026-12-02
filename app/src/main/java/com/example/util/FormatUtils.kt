package com.example.util

import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val unit = 1024.0
        val exp = (ln(bytes.toDouble()) / ln(unit)).toInt().coerceAtMost(4)
        val suffix = listOf("B", "KB", "MB", "GB", "TB")[exp]
        val value = bytes / unit.pow(exp)
        return if (value >= 100 || exp == 1) {
            String.format(Locale.US, "%.1f %s", value, suffix)
        } else {
            String.format(Locale.US, "%.2f %s", value, suffix)
        }
    }

    fun formatExactBytes(bytes: Long): String {
        return String.format(Locale.US, "%,d bytes", bytes)
    }

    fun formatShortDate(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        return SimpleDateFormat("MMM d, yyyy", Locale.US).format(date)
    }

    fun formatFullTimestamp(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(date)
    }

    fun parseHexColor(hex: String, fallback: Color = Color(0xFF2563EB)): Color {
        return runCatching {
            val cleaned = hex.removePrefix("#")
            val colorLong = when (cleaned.length) {
                6 -> ("FF$cleaned").toLong(16)
                8 -> cleaned.toLong(16)
                else -> return fallback
            }
            Color(colorLong)
        }.getOrDefault(fallback)
    }
}
