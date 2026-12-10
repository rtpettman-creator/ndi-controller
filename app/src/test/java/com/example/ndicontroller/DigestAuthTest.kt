package com.example.ndicontroller

import com.example.ndicontroller.http.DigestAuth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DigestAuthTest {
    @Test fun matchesRfc2617Example() {
        val challenge = DigestAuth.Challenge(
            realm = "testrealm@host.com",
            nonce = "dcd98b7102dd2f0e8b11d0f600bfb0c093",
            qop = "auth",
            opaque = "5ccc069c403ebaf9f0171e9517f40e41",
        )
        val header = DigestAuth.authorization(
            challenge, "Mufasa", "Circle Of Life", "GET", "/dir/index.html", 1, "0a4f113b",
        )
        assertTrue(header, header.contains("response=\"6629fae49393a05397450978507c4ef1\""))
    }

    @Test fun parsesCameraChallenge() {
        val h = "Digest realm=\"\", charset=\"UTF-8\", algorithm=MD5, nonce=\"6747bcd6:41ca\", qop=\"auth\""
        val c = DigestAuth.parseChallenge(h)
        assertNotNull(c)
        assertEquals("", c!!.realm)
        assertEquals("6747bcd6:41ca", c.nonce)
        assertEquals("auth", c.qop)
    }
}
