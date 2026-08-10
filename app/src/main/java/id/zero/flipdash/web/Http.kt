package id.zero.flipdash.web

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Socket

/**
 * The HTTP that this app needs and no more: one request in, one reply out, connection closed.
 * Keeping it here means [Routes] never touches a socket and reads as a list of endpoints.
 */

internal class Request(
    val method: String,
    val path: String,
    val query: String,
    val headers: Map<String, String>,
    val body: String
) {
    fun param(key: String): String? = query.split("&")
        .map { it.split("=", limit = 2) }
        .firstOrNull { it[0] == key }?.getOrNull(1)

    fun header(name: String): String? = headers[name.lowercase()]
}

internal class Reply(
    val code: Int,
    val type: String,
    val bytes: ByteArray,
    val extra: Map<String, String> = emptyMap()
)

internal fun reply(code: Int, type: String, body: String, extra: Map<String, String> = emptyMap()) =
    Reply(code, type, body.toByteArray(Charsets.UTF_8), extra)

internal fun json(body: String, code: Int = 200) = reply(code, "application/json", body)

internal fun readRequest(input: BufferedInputStream): Request? {
    val requestLine = readLine(input) ?: return null
    val parts = requestLine.split(" ")
    if (parts.size < 2) return null
    val target = parts[1]

    val headers = HashMap<String, String>()
    while (true) {
        val h = readLine(input) ?: break
        if (h.isEmpty()) break
        val i = h.indexOf(':')
        if (i > 0) headers[h.substring(0, i).trim().lowercase()] = h.substring(i + 1).trim()
    }
    val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
    val body = if (contentLength > 0) {
        val buf = ByteArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val n = input.read(buf, read, contentLength - read)
            if (n <= 0) break
            read += n
        }
        String(buf, 0, read, Charsets.UTF_8)
    } else ""

    return Request(
        method = parts[0],
        path = target.substringBefore('?'),
        query = target.substringAfter('?', ""),
        headers = headers,
        body = body
    )
}

private fun readLine(input: BufferedInputStream): String? {
    val bos = ByteArrayOutputStream()
    while (true) {
        val b = input.read()
        if (b == -1) return if (bos.size() == 0) null else bos.toString("UTF-8")
        if (b == '\n'.code) return bos.toString("UTF-8").trimEnd('\r')
        bos.write(b)
    }
}

internal fun Socket.send(r: Reply) {
    val head = buildString {
        append("HTTP/1.1 ${r.code} ${if (r.code == 200) "OK" else "ERR"}\r\n")
        append("Content-Type: ${r.type}\r\n")
        r.extra.forEach { (k, v) -> append("$k: $v\r\n") }
        append("Content-Length: ${r.bytes.size}\r\n")
        // fonts ship their own caching header; everything else must never be cached
        if (r.extra.keys.none { it.equals("Cache-Control", true) }) append("Cache-Control: no-store\r\n")
        append("Access-Control-Allow-Origin: *\r\n")
        append("Connection: close\r\n\r\n")
    }
    getOutputStream().apply {
        write(head.toByteArray(Charsets.UTF_8))
        write(r.bytes)
        flush()
    }
}
