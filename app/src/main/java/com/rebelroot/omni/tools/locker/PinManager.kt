/*
 * Omni Browser - A premium, private, and secure web browser.
 * Copyright (C) 2026 RebelRoot Ltd
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.rebelroot.omni.tools.locker

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class PinManager(context: Context) {

    companion object {
        private const val TAG = "PinManager"
        private const val LEGACY_PREFS = "omni_locker_prefs"
        private const val LEGACY_PIN_KEY = "in_app_pin"
        private const val SECURE_PREFS = "omni_locker_secure_prefs"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_FAILED_ATTEMPTS = "pin_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL_MS = "pin_lockout_until_ms"
        private const val PBKDF2_ITERATIONS = 120_000
        private const val KEY_LENGTH_BITS = 256
        private const val SALT_BYTES = 16
        private const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
        private const val LOCKOUT_DURATION_MS = 30_000L
    }

    private val appContext = context.applicationContext
    private val legacyPrefs = appContext.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
    private val securePrefs: SharedPreferences by lazy {
        EncryptedSharedPreferences.create(
            appContext,
            SECURE_PREFS,
            MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
    private val secureRandom = SecureRandom()

    init {
        migrateLegacyPlaintextPinIfNeeded()
    }

    private fun migrateLegacyPlaintextPinIfNeeded() {
        val legacyPin = legacyPrefs.getString(LEGACY_PIN_KEY, null) ?: return
        try {
            if (!securePrefs.contains(KEY_PIN_HASH) && legacyPin.isNotEmpty()) {
                storeHashedPin(legacyPin)
            }
            legacyPrefs.edit().remove(LEGACY_PIN_KEY).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed migrating legacy locker PIN", e)
        }
    }

    private fun derivePinHash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun storeHashedPin(pin: String) {
        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val hash = derivePinHash(pin, salt)
        securePrefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
            .apply()
    }

    fun isPinSet(): Boolean {
        migrateLegacyPlaintextPinIfNeeded()
        return securePrefs.contains(KEY_PIN_HASH) && securePrefs.contains(KEY_PIN_SALT)
    }

    fun setPin(pin: String) {
        storeHashedPin(pin)
        legacyPrefs.edit().remove(LEGACY_PIN_KEY).apply()
    }

    fun getRemainingLockoutSeconds(): Long {
        val lockoutUntil = securePrefs.getLong(KEY_LOCKOUT_UNTIL_MS, 0L)
        val remainingMs = lockoutUntil - System.currentTimeMillis()
        return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L) else 0L
    }

    fun verifyPin(pin: String): Boolean {
        migrateLegacyPlaintextPinIfNeeded()
        if (getRemainingLockoutSeconds() > 0L) {
            return false
        }
        val saltB64 = securePrefs.getString(KEY_PIN_SALT, null) ?: return false
        val expectedB64 = securePrefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expectedHash = Base64.decode(expectedB64, Base64.NO_WRAP)
        val candidateHash = derivePinHash(pin, salt)
        val matches = MessageDigest.isEqual(candidateHash, expectedHash)
        candidateHash.fill(0)

        if (matches) {
            securePrefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
                .apply()
            return true
        }

        val attempts = securePrefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
        val editor = securePrefs.edit().putInt(KEY_FAILED_ATTEMPTS, attempts)
        if (attempts >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
            editor.putLong(KEY_LOCKOUT_UNTIL_MS, System.currentTimeMillis() + LOCKOUT_DURATION_MS)
            editor.putInt(KEY_FAILED_ATTEMPTS, 0)
        }
        editor.apply()
        return false
    }
}
