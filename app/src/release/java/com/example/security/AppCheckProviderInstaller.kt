package com.example.security

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

internal object AppCheckProviderInstaller {
    @SuppressLint("DiscouragedApi")
    fun install(context: Context, @Suppress("UNUSED_PARAMETER") intent: Intent?) {
        val resId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName
        )
        if (resId != 0) {
            val siteKey = context.getString(resId)
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
            } else {
                Log.e(TAG, "Missing reCAPTCHA App Check configuration.")
            }
        } else {
            Log.e(TAG, "Missing reCAPTCHA App Check resource.")
        }
    }
}
