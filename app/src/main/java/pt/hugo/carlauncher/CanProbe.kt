package pt.hugo.carlauncher

import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

/**
 * Lê, no próprio rádio, os textos guardados dentro das apps do fabricante (código e manifesto)
 * para encontrar os nomes das mensagens (ações de broadcast) e dos campos que a app CAN usa.
 * Só lê ficheiros; não altera nada.
 */
object CanProbe {
    val targets = listOf("com.can.activity", "com.yecon.carsetting")

    private val hint = Regex(
        "(?i)(action|speed|rpm|engine|door|turn|light|lamp|mileage|odo|trip|radar|can|mcu|car|gear|fuel|temp)"
    )
    private val looksLikeName = Regex("^[A-Za-z_][A-Za-z0-9_.$]{2,90}$")

    data class Result(val pkg: String, val files: List<String>, val strings: List<String>, val error: String?)

    fun scan(ctx: Context, pkg: String): Result {
        val ai = try { ctx.packageManager.getApplicationInfo(pkg, 0) } catch (e: PackageManager.NameNotFoundException) {
            return Result(pkg, emptyList(), emptyList(), "Não instalada")
        }
        val files = mutableListOf<String>()
        val found = LinkedHashSet<String>()
        val errors = mutableListOf<String>()

        val apk = File(ai.sourceDir)
        files += apk.path
        try {
            ZipFile(apk).use { z ->
                for (e in z.entries()) {
                    val n = e.name
                    if ((n.startsWith("classes") && n.endsWith(".dex")) || n == "AndroidManifest.xml") {
                        val bytes = z.getInputStream(e).use { it.readBytes() }
                        if (n.endsWith(".dex")) dexStrings(bytes, 0, found) else axmlStrings(bytes, found)
                    }
                }
            }
        } catch (e: Exception) { errors += "apk: ${e.message}" }

        // Apps de sistema guardam muitas vezes o código já compilado em oat/<arch>/*.vdex|odex.
        apk.parentFile?.let { dir ->
            File(dir, "oat").walkTopDown().filter { it.isFile && (it.name.endsWith(".vdex") || it.name.endsWith(".odex")) }
                .forEach { f ->
                    files += f.path
                    try { scanEmbeddedDex(f, found) } catch (e: Exception) { errors += "${f.name}: ${e.message}" }
                }
        }

        val filtered = found.filter { looksLikeName.matches(it) && hint.containsMatchIn(it) }
            .filterNot { it.startsWith("android.") || it.startsWith("java.") || it.startsWith("kotlin") || it.startsWith("Landroid") }
            .sortedWith(compareBy({ !it.contains('.') }, { it }))
        return Result(pkg, files, filtered, errors.joinToString("; ").ifEmpty { null })
    }

    /** Ações de broadcast prováveis, para escutar ao vivo. */
    fun candidateActions(strings: Collection<String>): List<String> = strings.filter {
        it.count { c -> c == '.' } >= 2 && !it.contains('$') && !it.contains('/') &&
            (it.contains("action", true) || it.startsWith("com.can") || it.startsWith("com.yecon") ||
                it.startsWith("com.autochips") || it.contains("CAN", false) || it.contains("MCU", false))
    }.distinct().take(400)

    private fun scanEmbeddedDex(f: File, out: MutableSet<String>) {
        if (f.length() > 80L * 1024 * 1024) return
        val bytes = f.readBytes()
        var i = 0
        while (i < bytes.size - 112) {
            if (bytes[i] == 'd'.code.toByte() && bytes[i + 1] == 'e'.code.toByte() && bytes[i + 2] == 'x'.code.toByte() &&
                bytes[i + 3] == '\n'.code.toByte() && bytes[i + 7] == 0.toByte()
            ) {
                try { dexStrings(bytes, i, out) } catch (_: Exception) {}
                i += 112
            } else i++
        }
    }

    private fun uleb(buf: ByteArray, pos: IntArray): Int {
        var result = 0; var shift = 0
        while (true) {
            val b = buf[pos[0]++].toInt() and 0xff
            result = result or ((b and 0x7f) shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
        }
    }

    /** Tabela de textos de um ficheiro dex que começa em [base]. */
    private fun dexStrings(buf: ByteArray, base: Int, out: MutableSet<String>) {
        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        val count = bb.getInt(base + 0x38)
        val idsOff = bb.getInt(base + 0x3C)
        if (count <= 0 || count > 2_000_000) return
        for (k in 0 until count) {
            val off = bb.getInt(base + idsOff + k * 4)
            val pos = intArrayOf(base + off)
            if (pos[0] < 0 || pos[0] >= buf.size) continue
            uleb(buf, pos)
            var end = pos[0]
            while (end < buf.size && buf[end] != 0.toByte()) end++
            if (end - pos[0] in 3..200) out += String(buf, pos[0], end - pos[0], Charsets.UTF_8)
        }
    }

    /** Textos do manifesto binário (inclui as ações dos intent-filters). */
    private fun axmlStrings(buf: ByteArray, out: MutableSet<String>) {
        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        val p = 8
        if (bb.getShort(p).toInt() != 0x0001) return
        val headerSize = bb.getShort(p + 2).toInt()
        val count = bb.getInt(p + 8)
        val flags = bb.getInt(p + 16)
        val stringsStart = bb.getInt(p + 20)
        val utf8 = flags and 0x100 != 0
        for (k in 0 until count) {
            val so = p + stringsStart + bb.getInt(p + headerSize + k * 4)
            try {
                if (utf8) {
                    var q = so
                    q += if (buf[q].toInt() and 0x80 != 0) 2 else 1
                    var len = buf[q].toInt() and 0xff
                    if (len and 0x80 != 0) { len = ((len and 0x7f) shl 8) or (buf[q + 1].toInt() and 0xff); q += 2 } else q += 1
                    out += String(buf, q, len, Charsets.UTF_8)
                } else {
                    var len = bb.getShort(so).toInt() and 0xffff
                    var q = so + 2
                    if (len and 0x8000 != 0) { len = ((len and 0x7fff) shl 16) or (bb.getShort(q).toInt() and 0xffff); q += 2 }
                    out += String(buf, q, len * 2, Charsets.UTF_16LE)
                }
            } catch (_: Exception) {}
        }
    }
}
