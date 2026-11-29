package app.flowpulse.core.domain.port

import app.flowpulse.core.domain.model.AppearancePrefs
import kotlinx.coroutines.flow.Flow

public interface AppearanceReader {
    public fun observe(): Flow<AppearancePrefs>
}

public interface AppearanceWriter {
    public suspend fun update(transform: (AppearancePrefs) -> AppearancePrefs): Result<Unit>
}
