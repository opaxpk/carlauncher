package pt.hugo.carlauncher

import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

/**
 * Pequeno servidor de ficheiros na rede Wi-Fi do rádio (ex.: hotspot do iPhone).
 * O iPhone abre http://<ip-do-rádio>:8080 no Safari e descarrega os ficheiros. Só serve estes ficheiros.
 */
class WifiShare(private val files: Map<String, () -> ByteArray>) {
    private var server: ServerSocket? = null
    val port = 8080

    fun addresses(): List<String> = NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .map { "http://${it.hostAddress}:$port" }

    fun start() {
        if (server != null) return
        val s = ServerSocket(port)
        server = s
        Thread {
            while (!s.isClosed) {
                val c = try { s.accept() } catch (_: Exception) { break }
                Thread { handle(c) }.start()
            }
        }.start()
    }

    fun stop() { try { server?.close() } catch (_: Exception) {}; server = null }

    private fun handle(c: Socket) = c.use { sock ->
        val line = sock.getInputStream().bufferedReader().readLine() ?: return
        val path = line.split(' ').getOrNull(1)?.trimStart('/') ?: ""
        val out = sock.getOutputStream()
        val maker = files[path]
        if (maker != null) {
            val body = maker()
            val type = if (path.endsWith(".txt")) "text/plain; charset=utf-8" else "application/octet-stream"
            out.write(("HTTP/1.0 200 OK\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
                "Content-Disposition: attachment; filename=\"$path\"\r\nConnection: close\r\n\r\n").toByteArray())
            out.write(body)
        } else {
            val links = files.keys.joinToString("") { "<p><a href=\"/$it\" style=\"font-size:28px\">$it</a></p>" }
            val html = "<html><head><meta name=viewport content=\"width=device-width\"><meta charset=utf-8></head>" +
                "<body style=\"font-family:sans-serif;padding:20px\"><h2>Carlauncher</h2>" +
                "<p>Toca num ficheiro para o descarregar e depois envia-o ao Claude.</p>$links</body></html>"
            val b = html.toByteArray()
            out.write("HTTP/1.0 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray())
            out.write(b)
        }
        out.flush()
    }

    companion object {
        fun apkBytes(path: String) = File(path).readBytes()
    }
}
