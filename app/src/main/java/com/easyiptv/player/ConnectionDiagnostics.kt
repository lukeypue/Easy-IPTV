package com.easyiptv.player

import java.net.URI
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.RejectedExecutionException
import kotlin.coroutines.resume
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlinx.coroutines.*
import android.os.SystemClock

internal data class DiagnosticTarget(val scheme: String, val host: String, val port: Int) {
    val origin get() = "$scheme://$host:$port"
    val socketHost get() = host.removePrefix("[").removeSuffix("]")
}

/** Retain only the origin; never request a playlist, path, query or userinfo. */
internal fun diagnosticTarget(raw: String, defaultScheme: String = "https"): DiagnosticTarget? {
    val value = raw.trim()
    if (value.isEmpty() || value.length > 4096 || value.any { it.isWhitespace() || it.isISOControl() }) return null
    return try {
        val uri = URI(if (value.contains("://")) value else "$defaultScheme://$value")
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (host.startsWith("-") || host.contains('%')) return null
        val port = if (uri.port == -1) (if (scheme == "https") 443 else 80) else uri.port
        if (port !in 1..65535) return null
        DiagnosticTarget(scheme, host, port)
    } catch (_: Exception) { null }
}

internal data class DiagnosticSample(val ms: Double?, val supported: Boolean = true)
internal data class DiagnosticSummary(val samples: List<DiagnosticSample>) {
    val attempted get() = samples.count { it.supported }
    val failed get() = samples.count { it.supported && it.ms == null }
    val times get() = samples.mapNotNull { it.ms }
    val jitter get() = samples.zipWithNext().mapNotNull { (a, b) ->
        if (a.ms != null && b.ms != null) kotlin.math.abs(a.ms - b.ms) else null
    }.takeIf { it.isNotEmpty() }?.average()
    fun describe(isPing: Boolean): String {
        fun n(value: Double?) = value?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
        if (attempted == 0) return "Unavailable / no supported samples"
        val label = if (isPing) "No reply / loss" else "TCP failures"
        val percent = 100.0 * failed / attempted
        return "$label: $failed/$attempted (${n(percent)}%) • min/avg/max: ${n(times.minOrNull())}/${n(times.takeIf { it.isNotEmpty() }?.average())}/${n(times.maxOrNull())} ms • jitter: ${n(jitter)} ms" +
            if (samples.size > attempted) " • ${samples.size - attempted} unavailable" else ""
    }
}
internal data class DiagnosticHttpSummary(val statuses: List<Int?>) {
    fun describe(): String {
        val replies = statuses.filterNotNull()
        val codes = replies.groupingBy { it }.eachCount().toSortedMap().entries.joinToString { (code, count) -> "$code × $count" }
        return "No response: ${statuses.size - replies.size}/${statuses.size}" +
            if (codes.isNotEmpty()) " • HTTP status replies: $codes" else ""
    }
}
internal data class DiagnosticResult(val label: String, val ping: DiagnosticSummary, val tcp: DiagnosticSummary, val http: DiagnosticHttpSummary) {
    fun report() = "$label\nICMP: ${ping.describe(true)}\nTCP connect: ${tcp.describe(false)}\nHTTP HEAD: ${http.describe()}"
}

private val pingTime = Regex("""time[=<]\s*([0-9]+(?:\.[0-9]+)?)\s*ms""")
private val transmitted = Regex("""\b1 packets? transmitted\b""")
private suspend fun probePing(target: DiagnosticTarget): DiagnosticSample = runInterruptible(Dispatchers.IO) {
    var process: Process? = null
    try {
        val running = ProcessBuilder("ping", "-c", "1", "-W", "1", target.socketHost).redirectErrorStream(true).start()
        process = running
        if (!running.waitFor(1400, TimeUnit.MILLISECONDS)) DiagnosticSample(null, false)
        else {
            val output = running.inputStream.bufferedReader().use { it.readText() }
            val latency = pingTime.find(output)?.groupValues?.get(1)?.toDoubleOrNull()
            DiagnosticSample(latency, latency != null || transmitted.containsMatchIn(output))
        }
    } catch (e: InterruptedException) { throw e }
    catch (_: Exception) { DiagnosticSample(null, false) }
    finally { process?.destroyForcibly() }
}
// System DNS can block longer than the socket timeout. Bound both the waiting
// time and number of blocking workers, so a dead DNS server cannot stall the UI.
private val tcpWorkers = ThreadPoolExecutor(0, 4, 30L, TimeUnit.SECONDS,
    SynchronousQueue<Runnable>(), { work -> Thread(work, "RYZOD-diagnostic-tcp").apply { isDaemon = true } })
private suspend fun probeTcp(target: DiagnosticTarget): DiagnosticSample =
    withTimeoutOrNull(1500) {
        suspendCancellableCoroutine<DiagnosticSample> { continuation ->
            try {
                val future = tcpWorkers.submit {
                    val result = try {
                        val address = InetSocketAddress(target.socketHost, target.port)
                        val start = System.nanoTime()
                        Socket().use { it.connect(address, 1200) }
                        DiagnosticSample((System.nanoTime() - start) / 1_000_000.0)
                    } catch (_: Exception) { DiagnosticSample(null) }
                    continuation.resume(result)
                }
                continuation.invokeOnCancellation { future.cancel(true) }
            } catch (_: RejectedExecutionException) {
                continuation.resume(DiagnosticSample(null, false))
            }
        }
    } ?: DiagnosticSample(null)

// Independent client: no app cookies, auth headers, redirect following or streaming URL.
private val diagnosticHttp = OkHttpClient.Builder()
    .callTimeout(1400, TimeUnit.MILLISECONDS)
    .connectTimeout(1200, TimeUnit.MILLISECONDS)
    .followRedirects(false).followSslRedirects(false)
    .retryOnConnectionFailure(false).build()

private suspend fun probeHttp(target: DiagnosticTarget): Int? =
    withTimeoutOrNull(1500) {
        suspendCancellableCoroutine<Int?> { continuation ->
            val call = try {
                diagnosticHttp.newCall(Request.Builder().url(target.origin + "/").head()
                    .header("Connection", "close").build())
            } catch (_: Exception) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { continuation.resume(null) }
                override fun onResponse(call: Call, response: Response) {
                    response.use { continuation.resume(it.code) }
                }
            })
        }
    }


/** ICMP/TCP every two seconds; three origin-only HTTP HEAD checks per target. */
internal suspend fun runConnectionDiagnostics(targets: List<Pair<String, DiagnosticTarget>>,
    onProgress: (Int) -> Unit): List<DiagnosticResult> = coroutineScope {
    val started = SystemClock.elapsedRealtime()
    val jobs = targets.map { (label, target) ->
        async {
            val ping = mutableListOf<DiagnosticSample>()
            val tcp = mutableListOf<DiagnosticSample>()
            val http = async {
                listOf(0L, 30_000L, 58_000L).map { offset ->
                    delay((started + offset - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                    if (SystemClock.elapsedRealtime() - started < 60_000L) probeHttp(target) else null
                }
            }
            repeat(30) { i ->
                delay((started + i * 2000L - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                if (SystemClock.elapsedRealtime() - started < 60_000L) {
                    val p = async { probePing(target) }
                    val t = async { probeTcp(target) }
                    ping += p.await()
                    tcp += t.await()
                }
            }
            DiagnosticResult(label, DiagnosticSummary(ping), DiagnosticSummary(tcp), DiagnosticHttpSummary(http.await()))
        }
    }
    val progress = launch {
        repeat(60) {
            onProgress(((SystemClock.elapsedRealtime() - started) / 1000).toInt().coerceIn(0, 60))
            delay(1000)
        }
    }
    val results = jobs.awaitAll()
    delay((started + 60_000 - SystemClock.elapsedRealtime()).coerceAtLeast(0))
    progress.cancelAndJoin()
    onProgress(60)
    results
}
