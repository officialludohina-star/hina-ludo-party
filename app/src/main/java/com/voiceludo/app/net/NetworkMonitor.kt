package com.voiceludo.app.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// ============================================================================
// Sirf yeh batata hai ke PHONE ka internet (WiFi/mobile data) on hai ya nahi —
// yeh alag hai BackendClient.state se, jo batata hai ke hamare GAME-SERVER se
// connection bana hai ya nahi. Dono ko alag rakhne se sahi message dikha sakte
// hain: "internet band hai" vs "internet to hai lekin server tak nahi pohanch
// rahe" (ConnectionStatusOverlay isi farak se sahi wording chunta hai).
//
// Ab yeh DEFAULT network ko dekhta hai (WiFi <-> mobile data badalna bhi pakadta hai):
//   * network badla      -> purane network ke sockets pakka mare hue hain: foran naye (onNetworkSwitched)
//   * network gaya       -> ping ka intezaar kiye bagair socket foran gira do (onNetworkLost)
//   * network wapis aaya -> foran reconnect (onNetworkBack)
// ============================================================================
object NetworkMonitor {
    private val _hasInternet = MutableStateFlow(true)
    val hasInternet: StateFlow<Boolean> = _hasInternet

    private var started = false
    private var lastNetwork: Network? = null

    fun start(context: Context) {
        if (started) return
        started = true
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        _hasInternet.value = isCurrentlyConnected(cm)

        // minSdk 24 hai, isliye registerDefaultNetworkCallback (API 24+) safe hai.
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _hasInternet.value = true
                val prev = lastNetwork
                lastNetwork = network
                if (prev != null && prev != network) {
                    BackendClient.onNetworkSwitched()
                } else {
                    BackendClient.onNetworkBack()
                }
            }

            override fun onLost(network: Network) {
                // Naya network pehle hi aa chuka ho (handover) to purane ka onLost ignore.
                if (lastNetwork != network) return
                lastNetwork = null
                _hasInternet.value = isCurrentlyConnected(cm)
                BackendClient.onNetworkLost()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                _hasInternet.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }

            override fun onUnavailable() {
                _hasInternet.value = false
            }
        })
    }

    private fun isCurrentlyConnected(cm: ConnectivityManager): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
