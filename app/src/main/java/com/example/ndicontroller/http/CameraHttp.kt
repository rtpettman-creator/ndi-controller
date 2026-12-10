package com.example.ndicontroller.http

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/**
 * Talks to the RL500's web CGI (e.g. /cgi-bin/ptzctrl.cgi?ptzcmd&poscall&N) with Digest login.
 * [credentials] is read on every request, so changing the settings takes effect immediately.
 */
class CameraHttp(
    private val host: String,
    private val credentials: () -> Pair<String, String>?,
) {
    /** True when a username has been configured, i.e. HTTP control should be used. */
    val isConfigured: Boolean get() = !credentials()?.first.isNullOrBlank()

    suspend fun recallPreset(number: Int) = get("/cgi-bin/ptzctrl.cgi?ptzcmd&poscall&$number")
    suspend fun storePreset(number: Int) = get("/cgi-bin/ptzctrl.cgi?ptzcmd&posset&$number")

    /** Returns true on HTTP 200. Failures are logged without credentials. */
    private suspend fun get(pathAndQuery: String): Boolean = withContext(Dispatchers.IO) {
        val creds = credentials() ?: return@withContext false
        try {
            val first = open(pathAndQuery, null)
            if (first.responseCode == 200) { first.disconnect(); return@withContext true }
            val challenge = first.getHeaderField("WWW-Authenticate")?.let(DigestAuth::parseChallenge)
            first.disconnect()
            if (first.responseCode != 401 || challenge == null) {
                Log.w(TAG, "GET $pathAndQuery -> ${first.responseCode}")
                return@withContext false
            }
            val cnonce = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            val auth = DigestAuth.authorization(challenge, creds.first, creds.second, "GET", pathAndQuery, 1, cnonce)
            val second = open(pathAndQuery, auth)
            val code = second.responseCode
            second.disconnect()
            if (code != 200) Log.w(TAG, "GET $pathAndQuery -> $code (check username/password)")
            code == 200
        } catch (e: Exception) {
            Log.w(TAG, "GET $pathAndQuery failed: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    private fun open(pathAndQuery: String, authorization: String?): HttpURLConnection {
        val c = URL("http://$host$pathAndQuery").openConnection() as HttpURLConnection
        c.connectTimeout = 2000
        c.readTimeout = 3000
        c.instanceFollowRedirects = false
        authorization?.let { c.setRequestProperty("Authorization", it) }
        return c
    }

    private companion object { const val TAG = "CameraHttp" }
}
