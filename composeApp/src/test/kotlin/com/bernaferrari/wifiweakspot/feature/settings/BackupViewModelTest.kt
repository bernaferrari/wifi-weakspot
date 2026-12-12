package com.bernaferrari.wifiweakspot.feature.settings

import com.bernaferrari.wifiweakspot.core.backup.BackupService
import com.bernaferrari.wifiweakspot.core.backup.PreparedBackup
import com.bernaferrari.wifiweakspot.core.backup.RestoreResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BackupViewModelTest {
    @Test fun cancelPickerDoesNothingAndRepeatedClicksCannotStartConcurrentWrites() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val gate = CompletableDeferred<Unit>()
            var exports = 0
            var discarded = 0
            var launchCount = 0
            val service = object : BackupService {
                override suspend fun prepareExport() = object : PreparedBackup {
                    override suspend fun writeTo(destination: String) { exports++; gate.await() }
                    override fun discard() { discarded++ }
                }
                override suspend fun restoreFrom(source: String, confirmLegacyCopies: Boolean) = RestoreResult.Restored
            }
            val vm = BackupViewModel(service)
            vm.prepareExport()
            runCurrent()
            vm.launchExportPicker { launchCount++ }
            vm.launchExportPicker { launchCount++ }
            vm.exportTo(null)
            assertEquals(1, launchCount)
            assertEquals(1, discarded)
            assertFalse(vm.busy.value)
            vm.prepareExport()
            runCurrent()
            vm.launchExportPicker { launchCount++ }
            vm.exportTo("file-1")
            vm.exportTo("file-2")
            runCurrent()
            assertEquals(1, exports)
            assertTrue(vm.busy.value)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(2, discarded)
            assertEquals(BackupMessage.Exported, vm.message.value)
            assertFalse(vm.busy.value)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun untrackedCopiesRequireConfirmationAndCancelForgetsTheFile() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val calls = mutableListOf<Pair<String, Boolean>>()
            val service = object : BackupService {
                override suspend fun prepareExport(): PreparedBackup = error("unused")
                override suspend fun restoreFrom(source: String, confirmLegacyCopies: Boolean): RestoreResult {
                    calls += source to confirmLegacyCopies
                    return if (confirmLegacyCopies) RestoreResult.Restored else RestoreResult.ConfirmLegacyCopies
                }
            }
            val vm = BackupViewModel(service)
            vm.restoreFrom("one")
            advanceUntilIdle()
            assertEquals("one", vm.confirmCopies.value)
            vm.resolveLegacyRestore(false)
            vm.resolveLegacyRestore(true)
            vm.restoreFrom("two")
            advanceUntilIdle()
            vm.resolveLegacyRestore(true)
            advanceUntilIdle()
            assertEquals(listOf("one" to false, "two" to false, "two" to true), calls)
            assertEquals(BackupMessage.Restored, vm.message.value)
            assertNull(vm.confirmCopies.value)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun failureIsRecoverableAndDoesNotExposeExceptionText() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            var fail = true
            val service = object : BackupService {
                override suspend fun prepareExport(): PreparedBackup = error("private cache path")
                override suspend fun restoreFrom(source: String, confirmLegacyCopies: Boolean): RestoreResult {
                    if (fail) error("private path and contents")
                    return RestoreResult.AlreadyRestored
                }
            }
            val vm = BackupViewModel(service)
            vm.prepareExport()
            advanceUntilIdle()
            assertFalse(vm.chooseDestination.value)
            assertFalse(vm.busy.value)
            assertEquals(BackupMessage.ExportFailed, vm.message.value)
            vm.restoreFrom("archive")
            advanceUntilIdle()
            assertEquals(BackupMessage.RestoreFailed, vm.message.value)
            assertFalse(vm.busy.value)
            fail = false
            vm.restoreFrom("archive")
            advanceUntilIdle()
            assertEquals(BackupMessage.AlreadyRestored, vm.message.value)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun launchRestorePickerCatchingExceptionSetsRestoreFailed() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val service = object : BackupService {
                override suspend fun prepareExport(): PreparedBackup = error("unused")
                override suspend fun restoreFrom(source: String, confirmLegacyCopies: Boolean) = RestoreResult.Restored
            }
            val vm = BackupViewModel(service)
            vm.launchRestorePicker { throw RuntimeException("No activity found") }
            assertEquals(BackupMessage.RestoreFailed, vm.message.value)
        } finally { Dispatchers.resetMain() }
    }

}
