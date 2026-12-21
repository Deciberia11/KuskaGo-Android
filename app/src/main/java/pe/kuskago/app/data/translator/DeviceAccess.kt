package pe.kuskago.app.data.translator

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.UUID

/** La clave privada permanece en Android Keystore. Se firma el JSON exacto enviado. */
internal object DeviceAccess {
    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "kuska.device.v1"

    @Synchronized
    fun headers(body: String): Map<String, String> {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        if (!store.containsAlias(ALIAS)) {
            val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).apply {
                initialize(spec)
                generateKeyPair()
            }
        }
        val timestamp = System.currentTimeMillis() / 1000
        val nonce = UUID.randomUUID().toString()
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(store.getKey(ALIAS, null) as PrivateKey)
            update("KuskaIA-v1\nPOST\n/api/chat\n$timestamp\n$nonce\n".toByteArray(Charsets.UTF_8))
            update(body.toByteArray(Charsets.UTF_8))
            sign()
        }
        return mapOf(
            "X-Kuska-Key" to Base64.encodeToString(store.getCertificate(ALIAS).publicKey.encoded, Base64.NO_WRAP),
            "X-Kuska-Time" to timestamp.toString(),
            "X-Kuska-Nonce" to nonce,
            "X-Kuska-Signature" to Base64.encodeToString(signature, Base64.NO_WRAP)
        )
    }
}
