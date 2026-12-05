package app.flowpulse.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import app.flowpulse.core.data.db.FlowPulseDatabase
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.CoreFoundation.CFArrayGetCount
import platform.CoreFoundation.CFArrayGetValueAtIndex
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLSessionAuthChallengeCancelAuthenticationChallenge
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.credentialForTrust
import platform.Foundation.dataUsingEncoding
import platform.Foundation.serverTrust
import platform.Security.SecCertificateCopyData
import platform.Security.SecCertificateRef
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecRandomCopyBytes
import platform.Security.SecTrustCopyCertificateChain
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
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
public actual fun platformDataModule(): Module = module {
    single<SqlDriver> { NativeSqliteDriver(FlowPulseDatabase.Schema, DB_NAME) }
    single { createDataStore(documentsPath() + "/" + PREFS_NAME) }
    single<SecretVault> { IosKeychainVault() }
    single<HttpClientEngine> {
        Darwin.create {
            configureRequest { setTimeoutInterval(35.0) }
            handleChallenge { _, _, challenge, completionHandler ->
                val space = challenge.protectionSpace
                if (space.authenticationMethod != NSURLAuthenticationMethodServerTrust) {
                    completionHandler(NSURLSessionAuthChallengePerformDefaultHandling, null)
                    return@handleChallenge
                }
                val expectedPin = LanTlsPins.expectedPin(space.host, space.port.toInt())
                val trust = space.serverTrust
                if (expectedPin == null || trust == null) {
                    completionHandler(NSURLSessionAuthChallengePerformDefaultHandling, null)
                    return@handleChallenge
                }
                val leafFp = leafCertSha256(trust)
                if (leafFp == expectedPin) {
                    completionHandler(NSURLSessionAuthChallengeUseCredential, NSURLCredential.credentialForTrust(trust))
                } else {
                    completionHandler(NSURLSessionAuthChallengeCancelAuthenticationChallenge, null)
                }
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun leafCertSha256(trust: platform.Security.SecTrustRef): String? {
    val chain = SecTrustCopyCertificateChain(trust) ?: return null
    try {
        if (CFArrayGetCount(chain) <= 0L) return null
        val certRef: SecCertificateRef = CFArrayGetValueAtIndex(chain, 0L)?.reinterpret() ?: return null
        val derCf = SecCertificateCopyData(certRef) ?: return null
        val nsData = CFBridgingRelease(derCf) as? NSData ?: return null
        val len = nsData.length.toInt()
        if (len <= 0) return null
        val bytes = ByteArray(len)
        val ptr = nsData.bytes ?: return null
        bytes.usePinned { pinned ->
            memcpy(pinned.addressOf(0), ptr, len.convert())
        }
        return RelayCrypto.toBase64Url(RelayCrypto.sha256(bytes))
    } finally {
        CFRelease(chain)
    }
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

/**
 * Stores relay keys in the iOS Keychain (device-only, accessible after first unlock).
 *
 * Queries are real CFDictionaries with CFString keys and CF values. A Kotlin `Map` bridged with
 * `CFBridgingRetain` does not work here: the `kSec*` constants are raw CF pointers, so they end up as
 * boxed Kotlin objects, and the Keychain rejects the query without saving anything.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosKeychainVault : SecretVault {
    override fun put(key: String, value: String) {
        remove(key)
        @Suppress("CAST_NEVER_SUCCEEDS")
        val data = (value as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        withQuery(key) { query ->
            query.add(kSecValueData, data)
            CFDictionaryAddValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            SecItemAdd(query, null)
        }
    }

    override fun get(key: String): String? = memScoped {
        val result = alloc<CFTypeRefVar>()
        val status = withQuery(key) { query ->
            CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
            CFDictionaryAddValue(query, kSecMatchLimit, kSecMatchLimitOne)
            SecItemCopyMatching(query, result.ptr)
        }
        if (status != errSecSuccess) return null
        val nsData = CFBridgingRelease(result.value) as? NSData ?: return null
        NSString.create(data = nsData, encoding = NSUTF8StringEncoding)?.toString()
    }

    override fun remove(key: String) {
        withQuery(key) { query -> SecItemDelete(query) }
    }

    /** Builds the base query (class, service, account), runs [block], then frees the dictionary. */
    private inline fun withQuery(account: String, block: (CFMutableDictionaryRef?) -> Int): Int {
        val query = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        try {
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            query.add(kSecAttrService, SERVICE)
            query.add(kSecAttrAccount, account)
            return block(query)
        } finally {
            CFRelease(query)
        }
    }

    /** Adds a Foundation object (NSString / NSData) as a CF value. The dictionary keeps its own reference. */
    private fun CFMutableDictionaryRef?.add(key: CFStringRef?, value: Any) {
        val cfValue = CFBridgingRetain(value)
        try {
            CFDictionaryAddValue(this, key, cfValue)
        } finally {
            CFRelease(cfValue)
        }
    }

    private companion object {
        const val SERVICE = "app.flowpulse.vault"
    }
}
