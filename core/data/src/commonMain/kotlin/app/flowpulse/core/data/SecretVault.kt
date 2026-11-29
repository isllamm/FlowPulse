package app.flowpulse.core.data

/** Hardware-backed secret storage (Android Keystore, iOS Keychain, in-memory on JVM). */
internal interface SecretVault {
    fun put(key: String, value: String)
    fun get(key: String): String?
    fun remove(key: String)
}

/** OS cryptographically secure random generator (SecureRandom / SecRandomCopyBytes). */
internal expect fun secureRandomBytes(size: Int): ByteArray
