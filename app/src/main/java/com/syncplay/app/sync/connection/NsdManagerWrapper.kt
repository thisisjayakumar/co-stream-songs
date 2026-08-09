package com.syncplay.app.sync.connection

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton

data class LanPeerDevice(
    val serviceName: String,
    val hostAddress: InetAddress,
    val port: Int
)

@Singleton
@Suppress("DEPRECATION")
class NsdManagerWrapper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager

    private val SERVICE_TYPE_LINQ = "_linqmusic._tcp."
    private val SERVICE_TYPE_SYNC = "_syncplay._tcp."
    private val PREFIX_LINQ = "LinqMusic_"
    private val PREFIX_SYNC = "SyncPlay_"

    private val _discoveredLanPeers = MutableStateFlow<List<LanPeerDevice>>(emptyList())
    val discoveredLanPeers: StateFlow<List<LanPeerDevice>> = _discoveredLanPeers.asStateFlow()

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    fun registerService(port: Int, deviceName: String) {
        unregisterService()
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "$PREFIX_LINQ$deviceName"
            serviceType = SERVICE_TYPE_LINQ
            setPort(port)
        }

        registrationListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(NsdServiceInfo: NsdServiceInfo) {
                Timber.i("mDNS service registered on LAN: ${NsdServiceInfo.serviceName}")
            }

            override fun onRegistrationFailed(arg0: NsdServiceInfo, arg1: Int) {
                Timber.e("mDNS service registration failed: $arg1")
            }

            override fun onServiceUnregistered(arg0: NsdServiceInfo) {}
            override fun onUnregistrationFailed(arg0: NsdServiceInfo, arg1: Int) {}
        }

        nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
    }

    fun startDiscovery() {
        stopDiscovery()
        discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                Timber.i("mDNS discovery started for LAN peers")
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                val serviceTypeLower = service.serviceType.lowercase()
                val typeMatches = serviceTypeLower.contains("linqmusic") ||
                        serviceTypeLower.contains("syncplay") ||
                        serviceTypeLower.contains("_tcp")
                val nameMatches = service.serviceName.startsWith(PREFIX_LINQ) ||
                        service.serviceName.startsWith(PREFIX_SYNC) ||
                        service.serviceName.contains("LinqMusic") ||
                        service.serviceName.contains("SyncPlay")

                if (typeMatches || nameMatches) {
                    nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            Timber.e("mDNS service resolve failed: $errorCode")
                        }

                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            Timber.i("mDNS service resolved: ${serviceInfo.serviceName} at ${serviceInfo.host}:${serviceInfo.port}")
                            val cleanName = serviceInfo.serviceName
                                .removePrefix(PREFIX_LINQ)
                                .removePrefix(PREFIX_SYNC)

                            val peer = LanPeerDevice(
                                serviceName = cleanName,
                                hostAddress = serviceInfo.host,
                                port = serviceInfo.port
                            )
                            val current = _discoveredLanPeers.value.toMutableList()
                            val existingIndex = current.indexOfFirst {
                                it.serviceName.equals(cleanName, ignoreCase = true) || it.hostAddress == peer.hostAddress
                            }
                            if (existingIndex != -1) {
                                current[existingIndex] = peer
                            } else {
                                current.add(peer)
                            }
                            _discoveredLanPeers.value = current
                        }
                    })
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                val cleanName = service.serviceName.removePrefix(PREFIX_LINQ).removePrefix(PREFIX_SYNC)
                _discoveredLanPeers.value = _discoveredLanPeers.value.filterNot {
                    it.serviceName.equals(cleanName, ignoreCase = true)
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                nsdManager.stopServiceDiscovery(this)
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }

        nsdManager.discoverServices(SERVICE_TYPE_LINQ, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
    }

    fun unregisterService() {
        registrationListener?.let {
            try { nsdManager.unregisterService(it) } catch (e: Exception) {}
        }
        registrationListener = null
    }

    fun stopDiscovery() {
        discoveryListener?.let {
            try { nsdManager.stopServiceDiscovery(it) } catch (e: Exception) {}
        }
        discoveryListener = null
    }
}
