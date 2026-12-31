package com.lin0721.linmusic.feature.settings.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** Downloads only from the release URL and its HTTPS redirects. The file is always a contiguous prefix. */
internal class CarUpdateTransfer(
    private val client: OkHttpClient,
    private val chunkSize: Int = 2 * 1024 * 1024,
    private val parallelism: Int = 4
) {
    private val activeCalls = mutableSetOf<Call>()

    init {
        require(chunkSize > 0 && parallelism > 0)
    }

    fun cancelActiveCalls() = synchronized(activeCalls) {
        activeCalls.forEach { it.cancel() }
    }

    suspend fun <T> request(request: Request, read: suspend (Response) -> T): T {
        val context = currentCoroutineContext()
        val call = client.newCall(request)
        synchronized(activeCalls) {
            context.ensureActive()
            activeCalls.add(call)
        }
        try {
            return call.execute().use { read(it) }
        } finally {
            synchronized(activeCalls) { activeCalls.remove(call) }
        }
    }

    suspend fun download(url: String, total: Long, part: File, onProgress: (Long) -> Unit) {
        require(total > 0 && part.length() <= total)
        onProgress(part.length())
        if (part.length() == total) return

        try {
            // Small packages use the streaming path directly. A short probe tests actual Range support
            // and obtains the GitHub CDN redirect URL without repeating the redirect for each segment.
            if (total - part.length() > chunkSize.toLong()) {
                try {
                    downloadInChunks(url, total, part, onProgress)
                    return
                } catch (_: IOException) {
                    currentCoroutineContext().ensureActive()
                    // Range unsupported, expired CDN URL, or interrupted segment:
                    // keep the completed prefix and retry using the original release URL.
                    onProgress(part.length())
                }
            }
            downloadSequentially(url, total, part, onProgress)
        } catch (e: CancellationException) {
            onProgress(part.length())
            throw e
        }
    }

    private suspend fun downloadInChunks(url: String, total: Long, part: File, onProgress: (Long) -> Unit) {
        RandomAccessFile(part, "rw").use { file ->
            file.seek(file.length())
            val probeEnd = minOf(total - 1, file.filePointer + minOf(chunkSize, 64 * 1024) - 1)
            val probe = fetchRange(url, file.filePointer, probeEnd, total)
            currentCoroutineContext().ensureActive()
            file.write(probe.bytes)
            onProgress(file.filePointer)

            // Bound buffered data to four 2 MiB chunks, even on low-memory car head units.
            // Only write complete, validated segments in order so a pause can resume at file.length().
            while (file.filePointer < total) {
                currentCoroutineContext().ensureActive()
                val start = file.filePointer
                val progressLock = Any()
                var received = start
                fun reportBytes(count: Int) = synchronized(progressLock) {
                    received += count
                    onProgress(received)
                }
                coroutineScope {
                    try {
                        val downloads = (0 until parallelism)
                            .map { start + it * chunkSize.toLong() }
                            .takeWhile { it < total }
                            .map { offset ->
                                async(Dispatchers.IO) {
                                    fetchRange(probe.url, offset, minOf(total - 1, offset + chunkSize - 1), total, ::reportBytes)
                                }
                            }
                        for (download in downloads) {
                            val chunk = download.await()
                            currentCoroutineContext().ensureActive()
                            file.write(chunk.bytes)
                        }
                    } finally {
                        // A failed segment cancels outstanding calls immediately, not after the read timeout.
                        cancelActiveCalls()
                    }
                }
            }
        }
    }

    private data class RangeResult(val bytes: ByteArray, val url: String)

    private suspend fun fetchRange(
        url: String,
        start: Long,
        end: Long,
        total: Long,
        onBytes: (Int) -> Unit = {}
    ): RangeResult {
        val req = requestBuilder(url).header("Range", "bytes=$start-$end").build()
        return request(req) { res ->
            if (res.code != 206 || res.header("Content-Range") != "bytes $start-$end/$total") {
                throw IOException("服务器不支持指定的下载分段")
            }
            val body = res.body ?: throw IOException("安装包响应为空")
            val expected = (end - start + 1).toInt()
            if (body.contentLength() >= 0 && body.contentLength() != expected.toLong()) {
                throw IOException("下载分段大小不匹配")
            }
            val bytes = ByteArray(expected)
            body.byteStream().use { input ->
                var received = 0
                while (received < expected) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(bytes, received, expected - received)
                    if (count < 0) throw IOException("下载分段未完成")
                    received += count
                    onBytes(count)
                }
                if (input.read() != -1) throw IOException("下载分段大小超限")
            }
            RangeResult(bytes, res.request.url.toString())
        }
    }

    private suspend fun downloadSequentially(url: String, total: Long, part: File, onProgress: (Long) -> Unit) {
        var offset = part.length()
        if (offset == total) return
        val req = requestBuilder(url)
        if (offset > 0) req.header("Range", "bytes=$offset-")
        request(req.build()) { res ->
            when (res.code) {
                206 -> if (res.header("Content-Range") != "bytes $offset-${total - 1}/$total") {
                    throw IOException("续传范围不匹配")
                }
                200 -> offset = 0
                else -> throw IOException("下载失败 HTTP ${res.code}")
            }
            val body = res.body ?: throw IOException("安装包响应为空")
            if (body.contentLength() >= 0 && body.contentLength() != total - offset) {
                throw IOException("安装包大小不匹配")
            }
            RandomAccessFile(part, "rw").use { file ->
                file.setLength(offset)
                file.seek(offset)
                onProgress(offset)
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (file.filePointer + count > total) throw IOException("安装包大小超限")
                        file.write(buffer, 0, count)
                        onProgress(file.filePointer)
                    }
                }
                if (file.filePointer != total) throw IOException("下载未完成，将自动重试")
            }
        }
    }

    private fun requestBuilder(url: String) = Request.Builder().url(url).header("Accept-Encoding", "identity")
}
