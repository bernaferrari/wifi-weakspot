package com.bernaferrari.wifiweakspot.core.wifi

/** Android may hide the access point behind an empty or reserved address. */
internal fun accessPointAddress(bssid: String?): String? = bssid?.trim()?.lowercase()?.takeUnless {
    it.isBlank() || it == "02:00:00:00:00:00" || it == "00:00:00:00:00:00"
}
