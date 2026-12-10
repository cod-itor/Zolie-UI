package com.zolie.app.feature.home

import android.content.Context
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.FeedApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.safeApiCall
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.Json

class FeedRepository(
    private val feedApi: FeedApi,
    private val json: Json
) {
    suspend fun loadFeed(
        isGuest: Boolean,
        cursor: String? = null,
        limit: Int = 20
    ): ApiResult<CursorPageDto<PostDto>> = safeApiCall(json) {
        if (isGuest) {
            feedApi.publicFeed(cursor = cursor, limit = limit)
        } else {
            feedApi.home(cursor = cursor, limit = limit)
        }
    }
}

object RelativeTimeFormatter {
    private val ISO_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )

    fun format(isoInstant: String, nowMillis: Long = System.currentTimeMillis()): String {
        val parsedMillis = parseIsoMillis(isoInstant) ?: return ""
        val diffSeconds = ((nowMillis - parsedMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSeconds < 60L -> "now"
            diffSeconds < 3600L -> "${diffSeconds / 60L}m"
            diffSeconds < 86_400L -> "${diffSeconds / 3600L}h"
            diffSeconds < 604_800L -> "${diffSeconds / 86_400L}d"
            else -> "${diffSeconds / 604_800L}w"
        }
    }

    fun format(context: Context, isoInstant: String, nowMillis: Long = System.currentTimeMillis()): String {
        val parsedMillis = parseIsoMillis(isoInstant) ?: return ""
        val diffSeconds = ((nowMillis - parsedMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSeconds < 60L -> context.getString(R.string.time_now)
            diffSeconds < 3600L -> context.getString(R.string.time_minutes_short, diffSeconds / 60L)
            diffSeconds < 86_400L -> context.getString(R.string.time_hours_short, diffSeconds / 3600L)
            diffSeconds < 604_800L -> context.getString(R.string.time_days_short, diffSeconds / 86_400L)
            else -> context.getString(R.string.time_weeks_short, diffSeconds / 604_800L)
        }
    }

    private fun parseIsoMillis(raw: String): Long? {
        val trimmed = raw.trim()
        // Trim fractional nanoseconds down to milliseconds for SimpleDateFormat on API 24+
        val normalized = trimmed.replace(Regex("\\.(\\d{3})\\d+Z$"), ".$1Z")
        for (pattern in ISO_PATTERNS) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            val parsed = runCatching { sdf.parse(normalized)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}