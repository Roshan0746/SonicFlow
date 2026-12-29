package com.minimalpulse.music.core.network

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import okhttp3.Dns
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Tracks per-network IPv4 preference with a 24-hour TTL so Pixel Player
 * automatically avoids broken/slow IPv6 routes on Wi-Fi or mobile carriers
 * without modifying global device settings.
 */
object NetworkProfileStore {

    private const val PREFS_NAME = "pixel_player_network_profiles"
    private const val TTL_MS = 24L * 60L * 60L * 1000L

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        if (prefs == null) {
            synchronized(this) {
                if (prefs == null) {
                    prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                }
            }
        }
    }

    /**
     * Computes a compact, non-PII key for the currently active network.
     * Includes default gateway hash on Wi-Fi so different routers sharing 8.8.8.8 do not collide.
     */
    fun currentNetworkKey(): String {
        val ctx = appContext ?: return "unknown"
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "unknown"
        val activeNetwork = cm.activeNetwork ?: return "offline"
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return "unknown"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                val linkProps = cm.getLinkProperties(activeNetwork)
                val iface = linkProps?.interfaceName.orEmpty().ifBlank { "wlan" }
                val dnsHash = linkProps?.dnsServers
                    ?.mapNotNull { it.hostAddress }
                    ?.sorted()
                    ?.joinToString(",")
                    ?.hashCode() ?: 0
                val gwHash = linkProps?.routes
                    ?.firstOrNull { it.isDefaultRoute }
                    ?.gateway
                    ?.hostAddress
                    ?.hashCode() ?: 0
                "wifi:${iface}_${dnsHash}_${gwHash}"
            }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
                val carrier = tm?.networkOperator.orEmpty().ifBlank { "cell" }
                "mobile:$carrier"
            }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
    }

    fun shouldPreferIpv4(networkKey: String = currentNetworkKey()): Boolean {
        if (networkKey == "offline" || networkKey == "unknown") return false
        val sp = prefs ?: return false
        val savedAt = sp.getLong(networkKey, 0L)
        if (savedAt <= 0L) return false
        val age = System.currentTimeMillis() - savedAt
        if (age < 0L || age > TTL_MS) {
            sp.edit().remove(networkKey).apply()
            return false
        }
        return true
    }

    fun markPreferIpv4(networkKey: String = currentNetworkKey()) {
        if (networkKey == "offline" || networkKey == "unknown") return
        val sp = prefs ?: return
        pruneExpired(sp)
        sp.edit().putLong(networkKey, System.currentTimeMillis()).apply()
    }

    fun clearPreferIpv4(networkKey: String = currentNetworkKey()) {
        if (networkKey == "offline" || networkKey == "unknown") return
        prefs?.edit()?.remove(networkKey)?.apply()
    }

    private fun pruneExpired(sp: SharedPreferences) {
        val all = sp.all
        if (all.size < 20) return
        val now = System.currentTimeMillis()
        val editor = sp.edit()
        for ((k, v) in all) {
            val ts = v as? Long ?: continue
            if (now - ts > TTL_MS || now - ts < 0L) {
                editor.remove(k)
            }
        }
        editor.apply()
    }
}

/**
 * OkHttp DNS resolver that prioritizes IPv4 addresses first while preserving IPv6
 * fallback records for IPv6-only / NAT64 / DNS64 networks.
 */
object PreferIpv4Dns : Dns {
    @Throws(UnknownHostException::class)
    override fun lookup(hostname: String): List<InetAddress> {
        val all = Dns.SYSTEM.lookup(hostname)
        val (ipv4, ipv6) = all.partition { it is Inet4Address }
        return ipv4 + ipv6
    }
}
