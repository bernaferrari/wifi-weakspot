package com.bernaferrari.wifiweakspot.core.permissions

import android.graphics.BitmapFactory
import com.bernaferrari.wifiweakspot.core.platform.FloorplanPick
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException

private const val MAX_PLAN_BYTES = 20L * 1024 * 1024
private class FloorplanTooLarge : Exception()

/** The caller owns the file only after a successful decode. Run on the IO dispatcher. */
internal fun importFloorplan(folder: File, target: Long, open: () -> InputStream?): FloorplanPick {
    var pending: File? = null
    return try {
        check(folder.isDirectory || folder.mkdirs())
        val file = File.createTempFile("floorplan_${target}_", ".bin", folder)
        pending = file
        checkNotNull(open()).use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_PLAN_BYTES) throw FloorplanTooLarge()
                    output.write(buffer, 0, read)
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (bounds.outWidth.toLong() * bounds.outHeight > 100_000_000L) throw FloorplanTooLarge()
        // A readable header alone doesn't guarantee the image can be displayed.
        val preview = BitmapFactory.Options().apply { inSampleSize = (longest / 256).coerceAtLeast(1) }
        checkNotNull(BitmapFactory.decodeFile(file.absolutePath, preview)).recycle()
        storeUpright(file, bounds.outMimeType)
        if (file.length() > MAX_PLAN_BYTES) throw FloorplanTooLarge()
        pending = null
        FloorplanPick.Ready(target, file.absolutePath)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: FloorplanTooLarge) {
        FloorplanPick.TooLarge
    } catch (_: Exception) {
        FloorplanPick.Unreadable
    } finally {
        pending?.delete()
    }
}
