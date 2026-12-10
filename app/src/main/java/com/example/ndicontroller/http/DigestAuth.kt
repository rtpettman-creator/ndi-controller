package com.example.ndicontroller.http

import java.security.MessageDigest

/** HTTP Digest (RFC 2617, MD5, qop=auth) as used by the camera's web server. */
object DigestAuth {
    class Challenge(val realm: String, val nonce: String, val qop: String?, val opaque: String?)

    fun parseChallenge(header: String): Challenge? {
        if (!header.trim().startsWith("Digest", ignoreCase = true)) return null
        val params = Regex("""(\w+)=(?:"([^"]*)"|([^\s,]+))""")
            .findAll(header.substringAfter(' '))
            .associate { it.groupValues[1].lowercase() to it.groupValues[2].ifEmpty { it.groupValues[3] } }
        val nonce = params["nonce"] ?: return null
        // qop may list several options ("auth,auth-int"); we only use "auth".
        val qop = params["qop"]?.split(',')?.map { it.trim() }?.firstOrNull { it == "auth" }
        return Challenge(params["realm"] ?: "", nonce, qop, params["opaque"])
    }

    fun authorization(
        challenge: Challenge, user: String, password: String,
        method: String, uri: String, nonceCount: Int, cnonce: String,
    ): String {
        val ha1 = md5("$user:${challenge.realm}:$password")
        val ha2 = md5("$method:$uri")
        val nc = "%08x".format(nonceCount)
        val response = if (challenge.qop != null) {
            md5("$ha1:${challenge.nonce}:$nc:$cnonce:${challenge.qop}:$ha2")
        } else {
            md5("$ha1:${challenge.nonce}:$ha2")
        }
        return buildString {
            append("Digest username=\"$user\", realm=\"${challenge.realm}\", nonce=\"${challenge.nonce}\", uri=\"$uri\"")
            if (challenge.qop != null) append(", qop=${challenge.qop}, nc=$nc, cnonce=\"$cnonce\"")
            append(", response=\"$response\"")
            challenge.opaque?.let { append(", opaque=\"$it\"") }
        }
    }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
