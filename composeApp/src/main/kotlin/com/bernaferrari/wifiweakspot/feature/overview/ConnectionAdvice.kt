package com.bernaferrari.wifiweakspot.feature.overview

import com.bernaferrari.wifiweakspot.core.i18n.Strings
import com.bernaferrari.wifiweakspot.core.i18n.appStrings
import com.bernaferrari.wifiweakspot.core.model.NetworkStatus

data class ConnectionAdvice(val title: String, val explanation: String)

fun connectionAdvice(status: NetworkStatus, strings: Strings = appStrings): ConnectionAdvice = with(strings.analyze) { when {
    !status.isConnected -> ConnectionAdvice(
        strings.survey.connectToYourWifi,
        adviceNoWifiBody
    )
    !status.internetValidated -> ConnectionAdvice(
        adviceNoInternetTitle,
        adviceNoInternetBody
    )
    !status.hasSignalMeasurement -> ConnectionAdvice(
        adviceNoSignalTitle,
        adviceNoSignalBody
    )
    com.bernaferrari.wifiweakspot.core.wifi.SignalQuality.of(status.rssi).isProblem -> ConnectionAdvice(
        adviceWeakSignalTitle,
        adviceWeakSignalBody
    )
    else -> ConnectionAdvice(
        adviceGoodSignalTitle,
        adviceGoodSignalBody
    )
} }
