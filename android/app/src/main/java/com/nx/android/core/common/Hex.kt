package com.nx.android.core.common

import java.security.MessageDigest

private val DIGITS = "0123456789abcdef".toCharArray()

/** The bytes in hexadecimal, lower case. (`"%02x".format` a byte at a time is a formatter made for each: twenty for one SHA-1.) */
fun ByteArray.toHex(): String {
    val out = CharArray(size * 2)
    for (i in indices) {
        val b = this[i].toInt() and 0xFF
        out[i * 2] = DIGITS[b ushr 4]
        out[i * 2 + 1] = DIGITS[b and 0xF]
    }
    return String(out)
}

/** A text's SHA-1 in hexadecimal: the name a picture is kept under. */
fun sha1Hex(text: String): String = MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).toHex()
