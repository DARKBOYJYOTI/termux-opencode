package com.darkboyjyoti.opencode.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight local DNS-over-HTTPS (RFC 8484) proxy for Debian PRoot.
 *
 * Listens on 127.0.0.1:2053 (UDP + TCP). When PRoot runs with `-p` (port_switch),
 * loopback port 53 inside Debian is transparently rewritten to 2053 on the host,
 * routing all Debian DNS queries through Android's native OkHttp stack to Cloudflare
 * DoH (IPv4 + IPv6) with automatic fallback and in-memory TTL caching.
 */
object StandaloneDohProxy {
    const val LISTEN_HOST = "127.0.0.1"
    const val LISTEN_PORT = 2053

    private val DNS_MESSAGE_MEDIA = "application/dns-message".toMediaType()

    // IP literal endpoints first (zero bootstrap DNS loop, works on IPv4-only & IPv6-only networks),
    // followed by hostname fallback through Android's system resolver.
    private val DOH_ENDPOINTS = listOf(
        "https://1.1.1.1/dns-query",
        "https://[2606:4700:4700::1111]/dns-query",
        "https://1.0.0.1/dns-query",
        "https://cloudflare-dns.com/dns-query",
    )

    private data class CacheEntry(
        val responseWire: ByteArray,
        val expiresAtMs: Long,
    )

    private const val MAX_CACHE_ENTRIES = 256
    private const val MIN_TTL_MS = 30_000L
    private const val MAX_TTL_MS = 300_000L

    private val running = AtomicBoolean(false)
    private val lock = Any()

    @Volatile
    private var udpSocket: DatagramSocket? = null

    @Volatile
    private var tcpServer: ServerSocket? = null

    private val workerPool: ExecutorService = Executors.newCachedThreadPool { r ->
        Thread(r, "OpenCode-DoH-Worker").apply { isDaemon = true }
    }

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val isRunning: Boolean
        get() = running.get()

    fun ensureStartedAsync() {
        if (running.get()) return
        workerPool.execute { ensureStarted() }
    }

    fun ensureStarted(): Boolean {
        if (running.get()) return true
        synchronized(lock) {
            if (running.get()) return true
            var udp: DatagramSocket? = null
            var tcp: ServerSocket? = null
            return try {
                val addr = InetAddress.getByName(LISTEN_HOST)
                udp = DatagramSocket(LISTEN_PORT, addr).apply { reuseAddress = true }
                tcp = ServerSocket(LISTEN_PORT, 32, addr).apply { reuseAddress = true }
                udpSocket = udp
                tcpServer = tcp
                running.set(true)

                Thread({ runUdpLoop(udp) }, "OpenCode-DoH-UDP").apply {
                    isDaemon = true
                    start()
                }
                Thread({ runTcpLoop(tcp) }, "OpenCode-DoH-TCP").apply {
                    isDaemon = true
                    start()
                }
                true
            } catch (_: Throwable) {
                runCatching { udp?.close() }
                runCatching { tcp?.close() }
                udpSocket = null
                tcpServer = null
                running.set(false)
                false
            }
        }
    }

    private fun runUdpLoop(sock: DatagramSocket) {
        val buf = ByteArray(4096)
        while (running.get() && !sock.isClosed) {
            try {
                val packet = DatagramPacket(buf, buf.size)
                sock.receive(packet)
                val query = packet.data.copyOfRange(packet.offset, packet.offset + packet.length)
                val replyAddr = packet.address
                val replyPort = packet.port
                workerPool.execute {
                    val answer = resolveWire(query) ?: buildServFail(query)
                    if (answer != null && !sock.isClosed) {
                        runCatching {
                            sock.send(DatagramPacket(answer, answer.size, replyAddr, replyPort))
                        }
                    }
                }
            } catch (_: Throwable) {
                if (!running.get() || sock.isClosed) break
            }
        }
    }

    private fun runTcpLoop(server: ServerSocket) {
        while (running.get() && !server.isClosed) {
            try {
                val client = server.accept()
                workerPool.execute { handleTcpClient(client) }
            } catch (_: Throwable) {
                if (!running.get() || server.isClosed) break
            }
        }
    }

    private fun handleTcpClient(client: Socket) {
        runCatching {
            client.use { sock ->
                sock.soTimeout = 5000
                val dis = DataInputStream(sock.getInputStream())
                val dos = DataOutputStream(sock.getOutputStream())
                val len = dis.readUnsignedShort()
                if (len in 12..4096) {
                    val query = ByteArray(len)
                    dis.readFully(query)
                    val answer = resolveWire(query) ?: buildServFail(query)
                    if (answer != null) {
                        dos.writeShort(answer.size)
                        dos.write(answer)
                        dos.flush()
                    }
                }
            }
        }
    }

    private fun resolveWire(query: ByteArray): ByteArray? {
        if (query.size < 12) return null

        val key = buildCacheKey(query)
        val now = System.currentTimeMillis()
        if (key != null) {
            val hit = cache[key]
            if (hit != null && hit.expiresAtMs > now && hit.responseWire.size >= 12) {
                val copy = hit.responseWire.copyOf()
                copy[0] = query[0]
                copy[1] = query[1]
                return copy
            } else if (hit != null) {
                cache.remove(key)
            }
        }

        for (endpoint in DOH_ENDPOINTS) {
            val respBytes = queryEndpoint(endpoint, query)
            if (respBytes != null && respBytes.size >= 12) {
                // Copy transaction ID to match caller's query
                respBytes[0] = query[0]
                respBytes[1] = query[1]
                val rcode = respBytes[3].toInt() and 0x0F
                if (key != null && rcode == 0) {
                    if (cache.size >= MAX_CACHE_ENTRIES) {
                        evictExpiredOrOldest(now)
                    }
                    cache[key] = CacheEntry(
                        responseWire = respBytes.copyOf(),
                        expiresAtMs = now + MIN_TTL_MS.coerceAtMost(MAX_TTL_MS),
                    )
                }
                return respBytes
            }
        }
        return null
    }

    private fun queryEndpoint(url: String, query: ByteArray): ByteArray? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-message")
            .post(query.toRequestBody(DNS_MESSAGE_MEDIA))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.bytes()?.takeIf { it.size >= 12 }
        }
    }.getOrNull()

    private fun buildCacheKey(query: ByteArray): String? {
        if (query.size <= 12) return null
        // Question section (skip 12-byte header, which contains changing Transaction ID)
        val sb = StringBuilder((query.size - 12) * 2)
        for (i in 12 until query.size) {
            val v = query[i].toInt() and 0xFF
            sb.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return sb.toString()
    }

    private fun evictExpiredOrOldest(now: Long) {
        val iter = cache.entries.iterator()
        while (iter.hasNext()) {
            if (iter.next().value.expiresAtMs <= now) iter.remove()
        }
        if (cache.size >= MAX_CACHE_ENTRIES) {
            cache.clear()
        }
    }

    private fun buildServFail(query: ByteArray): ByteArray? {
        if (query.size < 12) return null
        val resp = query.copyOf()
        // QR = 1 (response), preserve OPCODE + RD, set RA = 1, RCODE = 2 (SERVFAIL)
        resp[2] = ((query[2].toInt() and 0x79) or 0x80).toByte()
        resp[3] = 0x82.toByte()
        // Zero answer/authority/additional counts
        resp[6] = 0; resp[7] = 0
        resp[8] = 0; resp[9] = 0
        resp[10] = 0; resp[11] = 0
        return resp
    }

    private val HEX = charArrayOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f')
}
