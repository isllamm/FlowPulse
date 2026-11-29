package app.flowpulse.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.flowpulse.core.data.db.FlowPulseDatabase
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/** JVM is for tests and desktop previews: in-memory DB, temp prefs file, in-memory vault. */
public actual fun platformDataModule(): Module = module {
    single<SqlDriver> {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { FlowPulseDatabase.Schema.create(it) }
    }
    single { createDataStore(File(System.getProperty("java.io.tmpdir"), PREFS_NAME).absolutePath) }
    single<SecretVault> { InMemorySecretVault() }
    single<HttpClientEngine> { OkHttp.create() }
}

internal actual fun secureRandomBytes(size: Int): ByteArray =
    ByteArray(size).also { SecureRandom().nextBytes(it) }

internal class InMemorySecretVault : SecretVault {
    private val map = ConcurrentHashMap<String, String>()
    override fun put(key: String, value: String) { map[key] = value }
    override fun get(key: String): String? = map[key]
    override fun remove(key: String) { map.remove(key) }
}
