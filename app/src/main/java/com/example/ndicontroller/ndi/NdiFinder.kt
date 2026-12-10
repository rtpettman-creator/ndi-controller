package com.example.ndicontroller.ndi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class NdiSource(val name: String, val url: String)

object NdiFinder {
    /**
     * Looks for NDI sources for roughly [durationMs]. [extraIps] is an optional comma-separated list of
     * camera IPs to query directly (useful when mDNS discovery is blocked on the Wi-Fi network).
     */
    suspend fun discover(extraIps: String? = null, durationMs: Int = 3000): List<NdiSource> =
        withContext(Dispatchers.IO) {
            if (!NdiNative.initialize()) return@withContext emptyList()
            val handle = NdiNative.findCreate(extraIps?.takeIf { it.isNotBlank() })
            if (handle == 0L) return@withContext emptyList()
            try {
                var latest = emptyArray<String>()
                val slice = 500
                repeat((durationMs / slice).coerceAtLeast(1)) {
                    latest = NdiNative.findSources(handle, slice)
                }
                latest.mapNotNull {
                    val parts = it.split('\t', limit = 2)
                    if (parts[0].isBlank()) null else NdiSource(parts[0], parts.getOrElse(1) { "" })
                }
            } finally {
                NdiNative.findDestroy(handle)
            }
        }
}
