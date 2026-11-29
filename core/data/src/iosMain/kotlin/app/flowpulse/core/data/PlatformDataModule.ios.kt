package app.flowpulse.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import app.flowpulse.core.data.db.FlowPulseDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * TODO(phase 4): move the DB to the App Group container
 * (NSFileManager.containerURLForSecurityApplicationGroupIdentifier) so the widget and
 * Live Activity can read and write the same database.
 */
public actual fun platformDataModule(): Module = module {
    single<SqlDriver> { NativeSqliteDriver(FlowPulseDatabase.Schema, DB_NAME) }
    single { createDataStore(documentsPath() + "/" + PREFS_NAME) }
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
