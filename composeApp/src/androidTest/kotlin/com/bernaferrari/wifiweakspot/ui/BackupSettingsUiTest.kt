package com.bernaferrari.wifiweakspot.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bernaferrari.wifiweakspot.core.backup.BackupDocumentPicker
import com.bernaferrari.wifiweakspot.core.backup.BackupService
import com.bernaferrari.wifiweakspot.core.backup.LocalBackupDocumentPicker
import com.bernaferrari.wifiweakspot.core.backup.PreparedBackup
import com.bernaferrari.wifiweakspot.core.backup.RestoreResult
import com.bernaferrari.wifiweakspot.core.i18n.en.EnStrings
import com.bernaferrari.wifiweakspot.feature.settings.BackupSettings
import com.bernaferrari.wifiweakspot.feature.settings.BackupViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupSettingsUiTest {
    @get:Rule val composeRule = createComposeRule()

    private class FakeBackupService : BackupService {
        var writtenTo: String? = null
        var restoredFrom = mutableListOf<String>()
        var restoreResult: RestoreResult = RestoreResult.Restored

        override suspend fun prepareExport(): PreparedBackup = object : PreparedBackup {
            override suspend fun writeTo(destination: String) {
                writtenTo = destination
            }

            override fun discard() = Unit
        }

        override suspend fun restoreFrom(source: String, confirmLegacyCopies: Boolean): RestoreResult {
            restoredFrom += source
            return restoreResult
        }
    }

    @Test
    fun exportAndRestoreFlowsShowTheirLocalizedResults() {
        val service = FakeBackupService()
        val viewModel = BackupViewModel(service)
        composeRule.setWifiWeakspotContent {
            CompositionLocalProvider(
                LocalBackupDocumentPicker provides { onExport, onRestore ->
                    BackupDocumentPicker(
                        export = { onExport("content://backup/out.zip") },
                        restore = { onRestore("content://backup/in.zip") }
                    )
                }
            ) {
                BackupSettings(viewModel = viewModel)
            }
        }

        composeRule.onNodeWithText(EnStrings.settings.exportBackup).performClick()
        composeRule.waitUntil(5_000) { service.writtenTo == "content://backup/out.zip" }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(EnStrings.settings.backupSaved).assertIsDisplayed()

        composeRule.onNodeWithText(EnStrings.settings.restoreBackup).performClick()
        composeRule.onNodeWithText(EnStrings.settings.restoreBackupExplanation).assertIsDisplayed()
        val firstRestoreMatches = composeRule.onAllNodesWithText(EnStrings.settings.restoreBackup)
        firstRestoreMatches[firstRestoreMatches.fetchSemanticsNodes().lastIndex].performClick()
        composeRule.waitUntil(5_000) { service.restoredFrom.size == 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(EnStrings.settings.backupRestored).assertIsDisplayed()

        composeRule.runOnIdle { service.restoreResult = RestoreResult.AlreadyRestored }
        composeRule.onNodeWithText(EnStrings.settings.restoreBackup).performClick()
        val secondRestoreMatches = composeRule.onAllNodesWithText(EnStrings.settings.restoreBackup)
        secondRestoreMatches[secondRestoreMatches.fetchSemanticsNodes().lastIndex].performClick()
        composeRule.waitUntil(5_000) { service.restoredFrom.size == 2 }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(EnStrings.settings.backupAlreadyRestored).assertIsDisplayed()
        assertEquals(listOf("content://backup/in.zip", "content://backup/in.zip"), service.restoredFrom)
    }
}
