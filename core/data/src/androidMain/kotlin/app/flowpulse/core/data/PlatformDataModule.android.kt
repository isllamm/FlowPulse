package app.flowpulse.core.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.flowpulse.core.data.db.FlowPulseDatabase
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

public actual fun platformDataModule(): Module = module {
    single<SqlDriver> { AndroidSqliteDriver(FlowPulseDatabase.Schema, androidContext(), DB_NAME) }
    single { createDataStore(androidContext().filesDir.resolve(PREFS_NAME).absolutePath) }
    single<SecretVault> { AndroidKeystoreVault(androidContext()) }
    single<HttpClientEngine> { OkHttp.create() }
}

internal actual fun secureRandomBytes(size: Int): ByteArray =
    ByteArray(size).also { SecureRandom().nextBytes(it) }

/** Seals relay keys with an AES-256-GCM master key in AndroidKeyStore (API 26+). */
internal class AndroidKeystoreVault(context: Context) : SecretVault {
    private val prefs = context.getSharedPreferences("flowpulse.vault", Context.MODE_PRIVATE)

    override fun put(key: String, value: String) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val ct = cipher.doFinal(value.encodeToByteArray())
            val packed = ByteArray(1 + iv.size + ct.size)
            packed[0] = iv.size.toByte()
            iv.copyInto(packed, 1)
            ct.copyInto(packed, 1 + iv.size)
            prefs.edit().putString(key, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
        }
    }

    override fun get(key: String): String? = runCatching {
        val encoded = prefs.getString(key, null) ?: return null
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLen = packed[0].toInt() and 0xff
        val iv = packed.copyOfRange(1, 1 + ivLen)
        val ct = packed.copyOfRange(1 + ivLen, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        cipher.doFinal(ct).decodeToString()
    }.getOrNull()

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "flowpulse_relay_vault_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
