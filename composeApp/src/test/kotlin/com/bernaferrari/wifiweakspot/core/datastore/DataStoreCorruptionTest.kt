package com.bernaferrari.wifiweakspot.core.datastore

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class DataStoreCorruptionTest {
    @Test fun corruptBytesRecoverToEmptyPreferences() = runTest {
        val file = File.createTempFile("corrupt-store", ".preferences_pb")
        try {
            // Garbage bytes where a serialized preferences proto belongs.
            file.writeBytes(byteArrayOf(0x0A, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x07, 0x12, 0x03))
            val store = createPreferencesDataStore { file }
            val key = stringPreferencesKey("seed")
            // Recovery yields defaults instead of throwing CorruptionException.
            assertNull(store.data.first()[key])

            // And the store is writable again after recovery.
            store.edit { it[key] = "again" }
            assertEquals("again", store.data.first()[key])
        } finally {
            file.delete()
        }
    }
}
