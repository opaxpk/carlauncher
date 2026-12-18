package pt.hugo.carlauncher

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Atualizações dentro da app: vê no GitHub qual é a última versão, descarrega o APK e abre o
 * instalador do Android. Da primeira vez o Android pede para autorizar o Carlauncher a instalar apps.
 */
object Updater {
    private const val API = "https://api.github.com/repos/opaxpk/carlauncher/releases/latest"
    const val APK = "https://github.com/opaxpk/carlauncher/releases/download/latest/carlauncher.apk"

    class Latest(val version: Int, val name: String)

    /** Número da última versão publicada (o "N" de "Carlauncher (versão N)"), ou null sem internet. */
    fun latest(): Latest? = try {
        val c = URL(API).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.connectTimeout = 8000; c.readTimeout = 8000
        val json = JSONObject(c.inputStream.bufferedReader().readText())
        val name = json.optString("name")
        Regex("""(\d+)\D*$""").find(name)?.groupValues?.get(1)?.toInt()?.let { Latest(it, name) }
    } catch (_: Exception) { null }

    fun current(a: Activity): Int = try {
        @Suppress("DEPRECATION") a.packageManager.getPackageInfo(a.packageName, 0).versionCode
    } catch (_: Exception) { 0 }

    fun canInstall(a: Activity) = a.packageManager.canRequestPackageInstalls()

    /** Abre o ecrã do Android onde se autoriza o Carlauncher a instalar atualizações. */
    fun askPermission(a: Activity) {
        a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.packageName)))
    }

    /** Descarrega o APK (corre fora do ecrã) e devolve o ficheiro, ou null se falhar. */
    fun download(a: Activity, progress: (Int) -> Unit): File? = try {
        val out = File(a.cacheDir, "update/carlauncher.apk").apply { parentFile?.mkdirs(); delete() }
        var url = URL(APK)
        var c: HttpURLConnection
        // O GitHub reencaminha para outro servidor: seguir os reencaminhamentos à mão.
        while (true) {
            c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 10000; c.readTimeout = 20000
            val code = c.responseCode
            if (code in 300..399) { url = URL(url, c.getHeaderField("Location")); c.disconnect(); continue }
            if (code != 200) throw Exception("HTTP $code")
            break
        }
        val total = c.contentLength.toLong()
        c.inputStream.use { input ->
            out.outputStream().use { o ->
                val buf = ByteArray(64 * 1024); var done = 0L; var n: Int
                while (input.read(buf).also { n = it } > 0) {
                    o.write(buf, 0, n); done += n
                    if (total > 0) progress((done * 100 / total).toInt())
                }
            }
        }
        out
    } catch (_: Exception) { null }

    fun install(a: Activity) {
        val uri = Uri.parse("content://" + a.packageName + ".apk/carlauncher.apk")
        a.startActivity(Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Entrega o APK descarregado ao instalador do Android (as apps não podem partilhar ficheiros por caminho). */
class ApkProvider : android.content.ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri) = "application/vnd.android.package-archive"
    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor =
        android.os.ParcelFileDescriptor.open(File(context!!.cacheDir, "update/carlauncher.apk"), android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): android.database.Cursor? {
        val f = File(context!!.cacheDir, "update/carlauncher.apk")
        return android.database.MatrixCursor(arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE))
            .apply { addRow(arrayOf<Any>("carlauncher.apk", f.length())) }
    }
    override fun insert(uri: Uri, v: android.content.ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
}
