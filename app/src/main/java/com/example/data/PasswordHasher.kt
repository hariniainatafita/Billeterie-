package com.example.data

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object PasswordHasher {
  fun sha256(raw: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest(raw.toByteArray(StandardCharsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }
}
