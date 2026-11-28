package com.bernaferrari.wifiweakspot.core.util

import com.bernaferrari.wifiweakspot.core.i18n.Strings
import com.bernaferrari.wifiweakspot.core.i18n.appStrings

/**
 * Short, friendly age such as "just now", "5 min ago", or "3 d ago". Non-breaking spaces keep
 * it on one line when it ends a wrapped sentence.
 */
fun relativeTime(timestampMillis: Long, nowMillis: Long = com.bernaferrari.wifiweakspot.core.util.nowMillis(), strings: Strings = appStrings): String {
    val seconds = ((nowMillis - timestampMillis) / 1000).coerceAtLeast(0)
    return when {
        seconds < 45 -> strings.common.justNow
        seconds < 3_600 -> strings.common.minutesAgo((seconds / 60).coerceAtLeast(1))
        seconds < 86_400 -> strings.common.hoursAgo(seconds / 3_600)
        else -> strings.common.daysAgo(seconds / 86_400)
    }
}
