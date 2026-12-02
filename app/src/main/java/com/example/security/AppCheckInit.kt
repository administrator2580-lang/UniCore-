package com.example.security

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp

private const val TAG = "AppCheckInit"

/**
 * Configures Firebase App Check before Compose UI or any Firebase call runs.
 * Delegates provider installation to build-variant source sets (debug vs release)
 * so DebugAppCheckProviderFactory is excluded from release builds.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        AppCheckProviderInstaller.install(context, intent)
    } catch (e: Throwable) {
        if (BuildConfig.DEBUG) {
            Log.e(TAG, "Failed to initialize Firebase App Check", e)
        } else {
            Log.e(TAG, "App Check initialization failed.")
        }
    }
}
