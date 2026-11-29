package app.flowpulse.core.health

import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.LogId
import app.flowpulse.core.domain.port.HealthPermissionPort
import app.flowpulse.core.domain.port.HealthSyncGateway
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.HealthKit.HKAuthorizationStatusSharingAuthorized
import platform.HealthKit.HKHealthStore
import platform.HealthKit.HKMetadataKeyExternalUUID
import platform.HealthKit.HKMetadataKeySyncIdentifier
import platform.HealthKit.HKMetadataKeySyncVersion
import platform.HealthKit.HKMetricPrefixMilli
import platform.HealthKit.HKQuantity
import platform.HealthKit.HKQuantitySample
import platform.HealthKit.HKQuantityType
import platform.HealthKit.HKQuantityTypeIdentifierDietaryWater
import platform.HealthKit.HKQuery
import platform.HealthKit.HKUnit
import platform.HealthKit.literUnitWithMetricPrefix
import platform.HealthKit.predicateForObjectsWithMetadataKey
import kotlin.coroutines.resume

public actual fun platformHealthModule(): Module = module {
    single { HealthKitGateway() }
    single<HealthSyncGateway>(PlatformHealth) { get<HealthKitGateway>() }
    single<HealthPermissionPort> { get<HealthKitGateway>() }
}

/**
 * Apple HealthKit water sync (MVP: water only).
 * Uses `HKMetadataKeySyncIdentifier` = [HydrationLog.id] so repeated saves replace rather than duplicate.
 */
internal class HealthKitGateway : HealthSyncGateway, HealthPermissionPort {
    private val store: HKHealthStore? by lazy {
        if (HKHealthStore.isHealthDataAvailable()) HKHealthStore() else null
    }
    private val waterType: HKQuantityType?
        get() = HKQuantityType.quantityTypeForIdentifier(HKQuantityTypeIdentifierDietaryWater)

    override fun isAvailable(): Boolean = HKHealthStore.isHealthDataAvailable() && waterType != null

    private fun isAuthorized(): Boolean {
        val s = store ?: return false
        val type = waterType ?: return false
        return s.authorizationStatusForType(type) == HKAuthorizationStatusSharingAuthorized
    }

    override suspend fun hasPermission(): Boolean = isAuthorized()

    override suspend fun requestPermission(): Boolean {
        val s = store ?: return false
        val type = waterType ?: return false
        if (isAuthorized()) return true
        return suspendCancellableCoroutine { cont ->
            s.requestAuthorizationToShareTypes(setOf(type), readTypes = null) { _, _ ->
                if (cont.isActive) cont.resume(isAuthorized())
            }
        }
    }

    override suspend fun writeWater(log: HydrationLog): Result<Unit> {
        val s = store ?: return Result.success(Unit)
        val type = waterType ?: return Result.success(Unit)
        if (!isAuthorized()) return Result.success(Unit)
        return runCatching {
            val unit = HKUnit.literUnitWithMetricPrefix(HKMetricPrefixMilli)
            val quantity = HKQuantity.quantityWithUnit(unit, doubleValue = log.amount.value.toDouble())
            val date = NSDate.dateWithTimeIntervalSince1970(log.loggedAt.toEpochMilliseconds() / 1000.0)
            val metadata: Map<Any?, *> = mapOf(
                HKMetadataKeyExternalUUID to log.id.value,
                HKMetadataKeySyncIdentifier to log.id.value,
                HKMetadataKeySyncVersion to 1,
            )
            val sample = HKQuantitySample.quantitySampleWithType(
                quantityType = type,
                quantity = quantity,
                startDate = date,
                endDate = date,
                metadata = metadata,
            )
            val saved = suspendCancellableCoroutine { cont ->
                s.saveObject(sample) { ok, err ->
                    if (!cont.isActive) return@saveObject
                    if (ok) cont.resume(Result.success(Unit))
                    else cont.resume(Result.failure(IllegalStateException(err?.localizedDescription ?: "HealthKit save failed")))
                }
            }
            saved.getOrThrow()
        }
    }

    override suspend fun deleteWater(id: LogId): Result<Unit> {
        val s = store ?: return Result.success(Unit)
        val type = waterType ?: return Result.success(Unit)
        if (!isAuthorized()) return Result.success(Unit)
        return runCatching {
            val predicate = HKQuery.predicateForObjectsWithMetadataKey(
                key = HKMetadataKeyExternalUUID,
                allowedValues = listOf(id.value),
            )
            suspendCancellableCoroutine<Unit> { cont ->
                s.deleteObjectsOfType(type, predicate = predicate) { _, _, _ ->
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }
}
