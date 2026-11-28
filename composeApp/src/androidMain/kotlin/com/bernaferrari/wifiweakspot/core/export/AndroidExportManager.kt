package com.bernaferrari.wifiweakspot.core.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val UnsafeFileNameCharacters = Regex("[^A-Za-z0-9._-]")

class AndroidExportManager(private val context: Context) : ExportManager {
    override suspend fun exportCsv(lines: List<String>, fileName: String, chooserTitle: String) {
        val file = withContext(Dispatchers.IO) {
            val safeName = fileName.replace(UnsafeFileNameCharacters, "_").trimStart('.').ifBlank { "export" }
            val folder = File(context.cacheDir, "shared").apply { check(isDirectory || mkdirs()) }
            runCatching {
                val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
                folder.listFiles { candidate -> candidate.name.endsWith(".csv") && candidate.lastModified() < cutoff }
                    ?.forEach { it.delete() }
            }
            val output = File(folder, "$safeName.csv")
            try {
                output.bufferedWriter().use { writer ->
                    lines.forEachIndexed { index, line ->
                        if (index > 0) writer.newLine()
                        writer.write(line)
                    }
                }
                output
            } catch (failure: Exception) {
                output.delete()
                throw failure
            }
        }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData = android.content.ClipData.newRawUri(chooserTitle, uri) }
            context.startActivity(
                Intent.createChooser(send, chooserTitle)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (cancelled: CancellationException) {
            file.delete()
            throw cancelled
        } catch (failure: Exception) {
            file.delete()
            throw failure
        }
    }
}
