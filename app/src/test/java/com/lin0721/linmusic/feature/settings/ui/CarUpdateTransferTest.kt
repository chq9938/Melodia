package com.lin0721.linmusic.feature.settings.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CarUpdateTransferTest {
    private val data = ByteArray(260) { (it * 17).toByte() }
    private val ranges = ConcurrentLinkedQueue<String>()

    private fun rangeResponse(request: RecordedRequest): MockResponse {
        val range = request.getHeader("Range") ?: return fullResponse()
        ranges.add(range)
        val match = Regex("bytes=([0-9]+)-([0-9]*)").matchEntire(range)!!
        val start = match.groupValues[1].toInt()
        val end = match.groupValues[2].toIntOrNull() ?: data.lastIndex
        return MockResponse().setResponseCode(206)
            .setHeader("Content-Range", "bytes $start-$end/${data.size}")
            .setBody(Buffer().write(data, start, end - start + 1))
    }

    private fun fullResponse() = MockResponse().setBody(Buffer().write(data))

    private fun withServer(handler: (RecordedRequest) -> MockResponse, test: (MockWebServer, File) -> Unit) {
        val server = MockWebServer()
        val part = File.createTempFile("car-update-", ".part")
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = handler(request)
        }
        server.start()
        try {
            test(server, part)
        } finally {
            part.delete()
            server.shutdown()
        }
    }

    private fun transfer(nanoTime: (() -> Long)? = null): CarUpdateTransfer {
        var tick = 0L
        return CarUpdateTransfer(OkHttpClient(), chunkSize = 32, parallelism = 4,
            nanoTime = nanoTime ?: { ++tick * 100L })
    }

    @Test
    fun downloadsInParallelAndAssemblesInOrder() {
        // All four workers must reach the server before any of them receive a response.
        val batch = CountDownLatch(4)
        withServer({ request ->
            val range = request.getHeader("Range")
            if (range != null && range in setOf("bytes=64-95", "bytes=96-127", "bytes=128-159", "bytes=160-191")) {
                batch.countDown()
                if (!batch.await(5, TimeUnit.SECONDS)) return@withServer MockResponse().setResponseCode(500)
            }
            rangeResponse(request)
        }) { server, part ->
            val progress = mutableListOf<Long>()
            runBlocking { transfer().download(server.url("/apk").toString(), data.size.toLong(), part) { progress.add(it) } }
            assertEquals(0L, batch.count)
            assertTrue(ranges.none { it.endsWith("-") })
            assertArrayEquals(data, part.readBytes())
            assertEquals(data.size.toLong(), progress.last())
            assertTrue(progress.zipWithNext().all { (a, b) -> a <= b })
            assertTrue(ranges.contains("bytes=256-259"))
        }
    }

    @Test
    fun resumesExistingContiguousPrefix() {
        withServer(::rangeResponse) { server, part ->
            part.writeBytes(data.copyOfRange(0, 19))
            runBlocking { transfer().download(server.url("/apk").toString(), data.size.toLong(), part) {} }
            assertEquals("bytes=19-50", ranges.first())
            assertArrayEquals(data, part.readBytes())
        }
    }

    @Test
    fun fallsBackWhenRangeIsIgnored() {
        withServer({ fullResponse() }) { server, part ->
            part.writeBytes(data.copyOfRange(0, 19))
            runBlocking { transfer().download(server.url("/apk").toString(), data.size.toLong(), part) {} }
            assertArrayEquals(data, part.readBytes())
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun rejectsInvalidSegmentAndResumesFromPersistedPrefix() {
        withServer({ request ->
            if (request.getHeader("Range") == "bytes=32-63") {
                MockResponse().setResponseCode(206)
                    .setHeader("Content-Range", "bytes 33-64/${data.size}")
                    .setBody(Buffer().write(ByteArray(32)))
            } else rangeResponse(request)
        }) { server, part ->
            runBlocking { transfer().download(server.url("/apk").toString(), data.size.toLong(), part) {} }
            assertArrayEquals(data, part.readBytes())
            assertTrue(ranges.contains("bytes=32-"))
        }
    }

    @Test
    fun switchesToSingleConnectionWhenParallelThroughputIsLower() {
        val times = ArrayDeque(listOf(0L, 100L, 100L, 1000L))
        withServer(::rangeResponse) { server, part ->
            runBlocking {
                transfer { times.removeFirst() }.download(server.url("/apk").toString(), data.size.toLong(), part) {}
            }
            assertArrayEquals(data, part.readBytes())
            assertTrue(ranges.contains("bytes=192-"))
            assertTrue(!ranges.contains("bytes=192-223"))
        }
    }

    @Test
    fun cancellationPreservesPrefixAndAllowsResume() {
        val batchStarted = CountDownLatch(1)
        val downloader = transfer()
        withServer({ request ->
            val response = rangeResponse(request)
            if (request.getHeader("Range") == "bytes=64-95" && batchStarted.count > 0) {
                batchStarted.countDown()
                response.setBodyDelay(5, TimeUnit.SECONDS)
            } else response
        }) { server, part ->
            val url = server.url("/apk").toString()
            runBlocking {
                val task = async(Dispatchers.IO) { downloader.download(url, data.size.toLong(), part) {} }
                assertTrue(batchStarted.await(5, TimeUnit.SECONDS))
                task.cancel()
                downloader.cancelActiveCalls()
                task.cancelAndJoin()
                assertEquals(64L, part.length())
                assertArrayEquals(data.copyOfRange(0, 64), part.readBytes())
                downloader.download(url, data.size.toLong(), part) {}
            }
            assertArrayEquals(data, part.readBytes())
        }
    }
}
