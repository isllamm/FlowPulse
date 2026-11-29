package app.flowpulse.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import app.flowpulse.core.data.db.FlowPulseDatabase
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFTypeRefVar
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecRandomDefault
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

public actual fun platformDataModule(): Module = module {
    single<SqlDriver> { NativeSqliteDriver(FlowPulseDatabase.Schema, DB_NAME) }
    single { createDataStore(documentsPath() + "/" + PREFS_NAME) }
    single<SecretVault> { IosKeychainVault() }
    single<HttpClientEngine> { Darwin.create() }
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun secureRandomBytes(size: Int): ByteArray {
    if (size == 0) return ByteArray(0)
    val bytes = ByteArray(size)
    bytes.usePinned { pinned ->
        val status = SecRandomCopyBytes(kSecRandomDefault, size.toULong(), pinned.addressOf(0))
        check(status == errSecSuccess) { "SecRandomCopyBytes failed: $status" }
    }
    return bytes
}

@OptIn(ExperimentalForeignApi::class)
private fun documentsPath(): String {
    val url: NSURL? = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return requireNotNull(url?.path) { "No documents directory" }
}

/** Stores relay keys in the iOS Keychain (device-only, accessible after first unlock). */
@OptIn(ExperimentalForeignApi::class)
internal class IosKeychainVault : SecretVault {
    override fun put(key: String, value: String) {
        remove(key)
        @Suppress("CAST_NEVER_SUCCEEDS")
        val data = (value as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        val query = mapOf<Any?, Any?>(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to SERVICE,
            kSecAttrAccount to key,
            kSecValueData to data,
            kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        )
        val cfRef = CFBridgingRetain(query)
        try {
            @Suppress("UNCHECKED_CAST")
            SecItemAdd(cfRef as CFDictionaryRef, null)
        } finally {
            CFBridgingRelease(cfRef)
        }
    }

    override fun get(key: String): String? = memScoped {
        val query = mapOf<Any?, Any?>(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to SERVICE,
            kSecAttrAccount to key,
            kSecReturnData to true,
            kSecMatchLimit to kSecMatchLimitOne,
        )
        val result = alloc<CFTypeRefVar>()
        val cfRef = CFBridgingRetain(query)
        val status = try {
            @Suppress("UNCHECKED_CAST")
            SecItemCopyMatching(cfRef as CFDictionaryRef, result.ptr)
        } finally {
            CFBridgingRelease(cfRef)
        }
        if (status != errSecSuccess) return null
        val nsData = CFBridgingRelease(result.value) as? NSData ?: return null
        NSString.create(data = nsData, encoding = NSUTF8StringEncoding)?.toString()
    }

    override fun remove(key: String) {
        val query = mapOf<Any?, Any?>(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to SERVICE,
            kSecAttrAccount to key,
        )
        val cfRef = CFBridgingRetain(query)
        try {
            @Suppress("UNCHECKED_CAST")
            SecItemDelete(cfRef as CFDictionaryRef)
        } finally {
            CFBridgingRelease(cfRef)
        }
    }

    private companion object {
        const val SERVICE = "app.flowpulse.vault"
    }
}
