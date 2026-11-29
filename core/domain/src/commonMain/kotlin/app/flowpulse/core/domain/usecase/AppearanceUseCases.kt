package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.AppearanceWriter
import kotlinx.coroutines.flow.Flow

public class ObserveAppearanceUseCase(private val reader: AppearanceReader) {
    public operator fun invoke(): Flow<AppearancePrefs> = reader.observe()
}

public class UpdateAppearanceUseCase(private val writer: AppearanceWriter) {
    public suspend operator fun invoke(transform: (AppearancePrefs) -> AppearancePrefs): Result<Unit> =
        writer.update(transform)
}
