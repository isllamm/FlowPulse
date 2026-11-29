package app.flowpulse.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.flowpulse.core.data.db.FlowPulseDatabase
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

/** JVM is for tests and desktop previews: in-memory DB, temp prefs file. */
public actual fun platformDataModule(): Module = module {
    single<SqlDriver> {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { FlowPulseDatabase.Schema.create(it) }
    }
    single { createDataStore(File(System.getProperty("java.io.tmpdir"), PREFS_NAME).absolutePath) }
}
