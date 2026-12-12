package com.unicore.core

/**
 * Runtime build configuration supplied by the host application module (:app or future :admin-app)
 * so :shared-core stays strictly decoupled from app-level BuildConfig or resource R classes.
 */
object CoreRuntimeConfig {
    const val DEFAULT_DATABASE_ID = "ai-studio-android-unicore-9b169dd7-0f78-40f7-9411-0587832d12de"

    @Volatile
    var isDebugBuild: Boolean = false
        private set

    @Volatile
    var firestoreDatabaseId: String = DEFAULT_DATABASE_ID
        private set

    fun initialize(
        isDebugBuild: Boolean,
        firestoreDatabaseId: String = DEFAULT_DATABASE_ID
    ) {
        this.isDebugBuild = isDebugBuild
        this.firestoreDatabaseId = firestoreDatabaseId.trim().ifBlank { DEFAULT_DATABASE_ID }
    }
}
