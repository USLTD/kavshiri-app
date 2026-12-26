package ge.usltd.autoconnect

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/** Non-exported, read-only provider for the one verified APK, with temporary URI grants. */
class UpdateFileProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    private fun checked(uri: Uri): File {
        if (URI != uri) throw IllegalArgumentException("Unknown update URI")
        val ctx = context ?: throw IllegalStateException("Context unavailable")
        return File(File(ctx.cacheDir, "updates"), "verified.apk")
    }

    override fun getType(uri: Uri): String {
        checked(uri)
        return "application/vnd.android.package-archive"
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        args: Array<out String>?,
        sort: String?
    ): Cursor {
        val file = checked(uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(columns)
        if (file.isFile) {
            val values = Array<Any?>(columns.size) { i ->
                when (columns[i]) {
                    OpenableColumns.DISPLAY_NAME -> "wifi-autoconnector.apk"
                    OpenableColumns.SIZE -> file.length()
                    else -> null
                }
            }
            cursor.addRow(values)
        }
        return cursor
    }

    @Throws(FileNotFoundException::class)
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if ("r" != mode) throw FileNotFoundException("Read only")
        return ParcelFileDescriptor.open(checked(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException()

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        args: Array<out String>?
    ): Int = throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int =
        throw UnsupportedOperationException()

    companion object {
        val URI: Uri = Uri.parse("content://ge.usltd.autoconnect.updates/verified.apk")
    }
}
