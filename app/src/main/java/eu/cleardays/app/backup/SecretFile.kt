package eu.cleardays.app.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keeps one text that only this app on this phone can read. Tests bring their own. */
interface SecretStore {
    /** Null when there is none, or none that can still be read. */
    fun read(): String?

    /** Throws [IOException]. */
    fun write(text: String)
}

/** Encrypted with a key that never leaves the phone. Lies where Android's backup does not look. */
class SecretFile(context: Context) : SecretStore {
    private val file = AtomicFile(File(context.noBackupFilesDir, "cloud"))

    override fun read(): String? = try {
        val all = file.readFully()
        val cipher = Cipher.getInstance(AES)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, IV_BYTES))
        cipher.doFinal(all, IV_BYTES, all.size - IV_BYTES).decodeToString()
    } catch (_: IOException) {
        null
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    override fun write(text: String) {
        val all = try {
            val cipher = Cipher.getInstance(AES)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            cipher.iv + cipher.doFinal(text.toByteArray())
        } catch (e: GeneralSecurityException) {
            throw IOException(e)
        }
        val out = file.startWrite()
        try {
            out.write(all)
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "cleardays-cloud"
        const val AES = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
