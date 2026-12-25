package com.quran.common.networking.dns

import okhttp3.Dns
import org.xbill.DNS.Address
import org.xbill.DNS.ExtendedResolver
import org.xbill.DNS.Lookup
import org.xbill.DNS.SimpleResolver
import java.net.InetAddress

class DnsFallback : Dns {
  @Volatile private var initialized = false
  @Volatile private var dnsJavaUnavailable = false

  override fun lookup(hostname: String): MutableList<InetAddress> {
    if (dnsJavaUnavailable) {
      return Dns.SYSTEM.lookup(hostname).toMutableList()
    }

    if (!initialized) {
      synchronized(this) {
        if (!initialized && !dnsJavaUnavailable) {
          try {
            val googleResolver = SimpleResolver("8.8.8.8")
            val cloudflareResolver = SimpleResolver("1.1.1.1")
            Lookup.setDefaultResolver(ExtendedResolver(arrayOf(googleResolver, cloudflareResolver)))
            initialized = true
          } catch (_: Throwable) {
            dnsJavaUnavailable = true
          }
        }
      }
    }

    if (dnsJavaUnavailable) {
      return Dns.SYSTEM.lookup(hostname).toMutableList()
    }

    return try {
      Address.getAllByName(hostname).toMutableList()
    } catch (t: Throwable) {
      if (t is Error) {
        dnsJavaUnavailable = true
      }
      Dns.SYSTEM.lookup(hostname).toMutableList()
    }
  }
}
