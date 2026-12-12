package com.reputationtenability.scanner.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

/** Stores the portal sign-in token encrypted with a hardware-backed key. */
class Session(context: Context) {
    // security-crypto 1.0.0 (stable) API: an AES-256-GCM key in the Android Keystore.
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        "rt_session",
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
        context,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var token: String?
        get() = prefs.getString("token", null)
        set(value) = prefs.edit().apply { if (value == null) remove("token") else putString("token", value) }.apply()

    var displayName: String?
        get() = prefs.getString("name", null)
        set(value) = prefs.edit().putString("name", value).apply()

    var email: String?
        get() = prefs.getString("email", null)
        set(value) = prefs.edit().apply { if (value == null) remove("email") else putString("email", value) }.apply()

    /** "admin" for staff (back office), "user" for a client. */
    var role: String?
        get() = prefs.getString("role", null)
        set(value) = prefs.edit().apply { if (value == null) remove("role") else putString("role", value) }.apply()

    /** PKCE-style verifier for a Google sign-in that is in progress in the browser. */
    var pendingGoogleVerifier: String?
        get() = prefs.getString("google_verifier", null)
        set(value) = prefs.edit().apply { if (value == null) remove("google_verifier") else putString("google_verifier", value) }.apply()

    fun clear() = prefs.edit().clear().apply()
}
