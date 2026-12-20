package com.cartographer.app

import android.content.Context
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.data.FieldLedgerExporter
import com.cartographer.app.data.ProgressBackupManager
import com.cartographer.app.data.SyllabusRepository
import com.cartographer.app.data.db.CartographerDatabase
import com.cartographer.app.data.prefs.UserPreferencesDataStore
import com.cartographer.app.domain.DagEngine

/**
 * Manual dependency container for Cartographer.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val appFilesDir: java.io.File
        get() = appContext.filesDir

    val syllabusRepository: SyllabusRepository by lazy {
        SyllabusRepository(appContext)
    }

    val database: CartographerDatabase by lazy {
        CartographerDatabase.create(appContext)
    }

    val userPreferences: UserPreferencesDataStore by lazy {
        UserPreferencesDataStore(appContext)
    }

    val assetResolver: AssetResolver by lazy {
        AssetResolver(appContext)
    }

    val dagEngine: DagEngine by lazy {
        DagEngine()
    }

    val progressBackupManager: ProgressBackupManager by lazy {
        ProgressBackupManager(appContext, database)
    }

    val fieldLedgerExporter: FieldLedgerExporter by lazy {
        FieldLedgerExporter(appContext)
    }
}
