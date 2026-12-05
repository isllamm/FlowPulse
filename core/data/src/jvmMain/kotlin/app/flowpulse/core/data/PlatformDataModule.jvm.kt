package app.flowpulse.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.flowpulse.core.data.db.FlowPulseDatabase
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** JVM is for tests and desktop previews: in-memory DB, temp prefs file, in-memory vault. */
public actual fun platformDataModule(): Module = module {
    single<SqlDriver> {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { FlowPulseDatabase.Schema.create(it) }
    }
    single { createDataStore(File(System.getProperty("java.io.tmpdir"), PREFS_NAME).absolutePath) }
    single<SecretVault> { InMemorySecretVault() }
    single<HttpClientEngine> { OkHttp.create { preconfigured = buildPinnedOkHttpClient() } }
}

private fun buildPinnedOkHttpClient(): OkHttpClient {
    val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
        init(null as KeyStore?)
    }
    val systemTrust = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
    val pinningTrust = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) =
            systemTrust.checkClientTrusted(chain, authType)

        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
            val leaf = chain.firstOrNull()
            if (leaf != null) {
                val fp = RelayCrypto.toBase64Url(RelayCrypto.sha256(leaf.encoded))
                if (LanTlsPins.matchesAnyPin(fp)) return
            }
            systemTrust.checkServerTrusted(chain, authType)
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = systemTrust.acceptedIssuers
    }
    val sslContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(pinningTrust), null)
    }
    val defaultVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
    val pinningVerifier = HostnameVerifier { hostname, session ->
        val expected = LanTlsPins.expectedPin(hostname, session.peerPort)
        if (expected != null) {
            val peerFp = (session.peerCertificates.firstOrNull() as? X509Certificate)
                ?.let { RelayCrypto.toBase64Url(RelayCrypto.sha256(it.encoded)) }
            peerFp == expected
        } else {
            defaultVerifier.verify(hostname, session)
        }
    }
    return OkHttpClient.Builder()
        .readTimeout(35, TimeUnit.SECONDS)
        .sslSocketFactory(sslContext.socketFactory, pinningTrust)
        .hostnameVerifier(pinningVerifier)
        .build()
}

internal actual fun secureRandomBytes(size: Int): ByteArray =
    ByteArray(size).also { SecureRandom().nextBytes(it) }

internal class InMemorySecretVault : SecretVault {
    private val map = ConcurrentHashMap<String, String>()
    override fun put(key: String, value: String) { map[key] = value }
    override fun get(key: String): String? = map[key]
    override fun remove(key: String) { map.remove(key) }
}
