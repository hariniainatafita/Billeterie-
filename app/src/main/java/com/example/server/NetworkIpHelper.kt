package com.example.server

import java.net.Inet4Address
import java.net.NetworkInterface

object NetworkIpHelper {
  fun getLocalIpv4Address(): String? {
    return try {
      val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
      val candidates = mutableListOf<String>()
      for (networkInterface in interfaces) {
        if (!networkInterface.isUp || networkInterface.isLoopback) continue
        for (address in networkInterface.inetAddresses.toList()) {
          if (address is Inet4Address && !address.isLoopbackAddress) {
            val host = address.hostAddress ?: continue
            if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
              return host
            }
            candidates.add(host)
          }
        }
      }
      candidates.firstOrNull()
    } catch (_: Exception) {
      null
    }
  }
}
