package com.bernaferrari.wifiweakspot.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile

internal fun createPreferencesDataStore(produceFile: () -> java.io.File): DataStore<Preferences> {
    return PreferenceDataStoreFactory.create(
        corruptionHandler = androidx.datastore.core.handlers.ReplaceFileCorruptionHandler {
            androidx.datastore.preferences.core.emptyPreferences()
        },
        produceFile = produceFile
    )
}

fun createDataStore(context: Context): DataStore<Preferences> {
    return createPreferencesDataStore { context.preferencesDataStoreFile(DATASTORE_FILE_NAME) }
}

const val DATASTORE_FILE_NAME = "wifiweakspot.preferences_pb"
