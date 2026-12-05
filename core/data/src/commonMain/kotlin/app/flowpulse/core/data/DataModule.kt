package app.flowpulse.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import app.cash.sqldelight.db.SqlDriver
import app.flowpulse.core.data.db.FlowPulseDatabase
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.AppearanceWriter
import app.flowpulse.core.domain.port.ConnectorGateway
import app.flowpulse.core.domain.port.FlowSignalSource
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.HydrationPrefsWriter
import app.flowpulse.core.domain.port.HydrationReader
import app.flowpulse.core.domain.port.HydrationWriter
import app.flowpulse.core.domain.port.IdGenerator
import app.flowpulse.core.domain.port.NudgeEventReader
import app.flowpulse.core.domain.port.NudgeEventWriter
import app.flowpulse.core.domain.port.ReliefHistoryReader
import app.flowpulse.core.domain.port.RitualWriter
import app.flowpulse.core.domain.port.SignalSink
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.port.VesselPresetReader
import app.flowpulse.core.domain.port.VesselPresetWriter
import app.flowpulse.core.domain.port.WorkSessionReader
import app.flowpulse.core.domain.port.WorkSessionWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.Path.Companion.toPath
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module
import kotlin.uuid.Uuid

/** Platform pieces: SQLite driver and DataStore file path. */
public expect fun platformDataModule(): Module

internal const val DB_NAME = "flowpulse.db"
internal const val PREFS_NAME = "flowpulse.preferences_pb"
internal val IO = named("io")

internal fun createDataStore(path: String): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(produceFile = { path.toPath() })

public val dataModule: Module = module {
    includes(platformDataModule())

    single<CoroutineDispatcher>(IO) { Dispatchers.IO }
    single<TimeSource> { TimeSource.System }
    single<IdGenerator> { IdGenerator { Uuid.random().toString() } }
    single { FlowPulseDatabase(get<SqlDriver>()) }

    single { SqlDelightHydrationRepository(get(), get(), get(IO)) }
    single<HydrationReader> { get<SqlDelightHydrationRepository>() }
    single<HydrationWriter> { get<SqlDelightHydrationRepository>() }

    single { SqlDelightVesselPresetRepository(get(), get(IO)) }
    single<VesselPresetReader> { get<SqlDelightVesselPresetRepository>() }
    single<VesselPresetWriter> { get<SqlDelightVesselPresetRepository>() }

    single { SqlDelightRitualRepository(get(), get(), get(IO)) }
    single<RitualWriter> { get<SqlDelightRitualRepository>() }
    single<ReliefHistoryReader> { get<SqlDelightRitualRepository>() }

    single { SqlDelightWorkSessionRepository(get(), get(), get(IO)) }
    single<WorkSessionWriter> { get<SqlDelightWorkSessionRepository>() }
    single<WorkSessionReader> { get<SqlDelightWorkSessionRepository>() }

    single { SqlDelightNudgeEventRepository(get(), get(IO)) }
    single<NudgeEventReader> { get<SqlDelightNudgeEventRepository>() }
    single<NudgeEventWriter> { get<SqlDelightNudgeEventRepository>() }

    single { DataStorePrefs(get()) }
    single<HydrationPrefsReader> { get<DataStorePrefs>() }
    single<HydrationPrefsWriter> { get<DataStorePrefs>() }
    single<AppearanceReader> { get<DataStorePrefs>().appearance }
    single<AppearanceWriter> { get<DataStorePrefs>().appearanceWriter }

    single { InAppSignalSource() } bind FlowSignalSource::class
    single<SignalSink> { get<InAppSignalSource>() }

    single { GitRelayConnector(get(), get(), get(), get(IO), lanDiscovery = getOrNull()) } bind FlowSignalSource::class
    single<ConnectorGateway> { get<GitRelayConnector>() }
}
