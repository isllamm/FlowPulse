package app.flowpulse.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.flowpulse.core.data.db.FlowPulseDatabase
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

public actual fun platformDataModule(): Module = module {
    single<SqlDriver> { AndroidSqliteDriver(FlowPulseDatabase.Schema, androidContext(), DB_NAME) }
    single { createDataStore(androidContext().filesDir.resolve(PREFS_NAME).absolutePath) }
}
