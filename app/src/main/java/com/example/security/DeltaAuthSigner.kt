package com.example.security

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object DeltaAuthSigner {

    fun currentTimestampSeconds(): String {
        return (System.currentTimeMillis() / 1000L).toString()
    }

    /**
     * Official Delta Exchange v2 HMAC-SHA256 signature:
     * message = method + timestamp + path + queryString + body
     */
    fun signRequest(
        secret: String,
        method: String,
        timestamp: String,
        path: String,
        queryString: String = "",
        body: String = ""
    ): String {
        val payload = buildString {
            append(method.uppercase())
            append(timestamp)
            append(path)
            append(queryString)
            append(body)
        }
        val mac = Mac.getInstance("HmacSHA256")
        val keySpec = SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256")
        mac.init(keySpec)
        val rawHmac = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        return rawHmac.joinToString(separator = "") { byte ->
            "%02x".format(byte)
        }
    }
}
