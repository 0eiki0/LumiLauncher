package com.minimal.launcher

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager

/** Hilfen, um im Energiesparmodus oder im Mobilfunk weniger im Voraus zu laden. */
object Power {
    fun saving(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

    /** WLAN o. Ä. (nicht getaktet) und kein Energiesparmodus. */
    fun cheapToPrefetch(context: Context): Boolean {
        if (saving(context)) return false
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) return true
        // Viele VPN-Apps gelten immer als getaktet, auch im WLAN. Dann zählt das Netz darunter.
        @Suppress("DEPRECATION")
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && cm.allNetworks.any { n ->
            cm.getNetworkCapabilities(n)?.let {
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                    it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            } == true
        }
    }
}
