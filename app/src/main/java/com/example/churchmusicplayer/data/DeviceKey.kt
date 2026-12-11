package com.example.churchmusicplayer.data

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.annotation.RequiresApi
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * The key the media server knows this device by.
 *
 * A name is only what a device says about itself, and two phones can say the
 * same one, so the server tells devices apart — and grants one admin — by a key
 * instead (the user, 2026-12-11). It is an EC P-256 pair made once in Android
 * Keystore: the private half never leaves it, so the public half the server
 * keeps lets nobody pass as this device, and each connection proves it by
 * signing a challenge the server makes up for that connection alone.
 *
 * Note(yoochan.kim): Keystore makes such a key from Android 6 on. Before that,
 * or if Keystore fails, there is no key and the device is known by its name, as
 * every device was before keys.
 */
object DeviceKey {
    private const val ALIAS = "media-server-device"
    private const val KEYSTORE = "AndroidKeyStore"

    /** The public half as SPKI DER in base64, as hello carries it; null where there is no key. */
    fun publicKey(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        return runCatching {
            Base64.encodeToString(ensured().getCertificate(ALIAS).publicKey.encoded, Base64.NO_WRAP)
        }.getOrNull()
    }

    /** The challenge's bytes signed with SHA256withECDSA, DER in base64, as proveDevice carries it. */
    fun sign(challenge: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        return runCatching {
            val signature = Signature.getInstance("SHA256withECDSA").apply {
                initSign(ensured().getKey(ALIAS, null) as PrivateKey)
                update(Base64.decode(challenge, Base64.DEFAULT))
            }.sign()
            Base64.encodeToString(signature, Base64.NO_WRAP)
        }.getOrNull()
    }

    /** Keystore with this device's pair in it, made the first time it is asked for. */
    @RequiresApi(Build.VERSION_CODES.M)
    private fun ensured(): KeyStore {
        val keys = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        if (keys.containsAlias(ALIAS)) return keys
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE).apply {
            initialize(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build()
            )
        }.generateKeyPair()
        return KeyStore.getInstance(KEYSTORE).apply { load(null) }
    }
}
