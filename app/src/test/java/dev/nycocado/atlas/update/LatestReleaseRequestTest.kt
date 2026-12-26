package dev.nycocado.atlas.update

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

// What GitHub receives, read off a socket, so what the platform adds by itself is seen too.
class LatestReleaseRequestTest {
    private val headers = mutableMapOf<String, String>()

    @Test
    fun theRequestNamesTheAppAloneAndNoVersionOfTheApi() {
        assertEquals("{}", fetchFromLocalServer())

        assertEquals("DoomlingsAtlas", headers["user-agent"])
        assertEquals(emptyList<String>(), headers.keys.filter { "version" in it })
        assertEquals("application/vnd.github+json", headers["accept"])
    }

    private fun fetchFromLocalServer(): String? =
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val answering =
                thread {
                    server.accept().use { socket ->
                        socket
                            .getInputStream()
                            .bufferedReader()
                            .lineSequence()
                            .drop(1)
                            .takeWhile { it.isNotEmpty() }
                            .forEach { headers[it.substringBefore(':').lowercase()] = it.substringAfter(':').trim() }
                        socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\n{}".toByteArray())
                    }
                }
            runBlocking { fetchLatestRelease("http://${server.inetAddress.hostAddress}:${server.localPort}/") }
                .also { answering.join() }
        }
}
