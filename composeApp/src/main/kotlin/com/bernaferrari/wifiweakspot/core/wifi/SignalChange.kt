package com.bernaferrari.wifiweakspot.core.wifi

import com.bernaferrari.wifiweakspot.core.i18n.SurveyStrings

/** Keep the measured values visible, but avoid interpreting small fluctuations as improvements. */
internal const val SIGNAL_CHANGE_DB = 4

internal fun SurveyStrings.signalChange(deltaDb: Int): String = when {
    deltaDb >= SIGNAL_CHANGE_DB -> dbStronger(deltaDb)
    deltaDb <= -SIGNAL_CHANGE_DB -> dbWeaker(-deltaDb)
    else -> sameAsLastTime
}
