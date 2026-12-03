package com.mozammil.verieon.test

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Test-only HTTP stub: answers OkHttp requests from in-memory
 * handlers, with no socket at all.
 *
 * (The JDK `com.sun.net.httpserver.HttpServer` is NOT on the
 * Android unit-test compile classpath — the test compile runs
 * against android.jar — so the earlier server-based tests failed
 * CI with "Unresolved reference 'sun'". An OkHttp interceptor
 * stubs the same responses without any new dependency.)
 */
class StubHttpInterceptor : Interceptor {

    private val handlers = mutableMapOf<String, (Request) -> Pair<Int, String>>()
    private val callCounts = mutableMapOf<String, Int>()

    /** Answer [path] (encoded path, e.g. "/api/get") with a fixed response. */
    fun respond(path: String, status: Int, body: String) {
        handlers[path] = { status to body }
    }

    /** Answer [path] with a response computed from the request. */
    fun respond(path: String, handler: (Request) -> Pair<Int, String>) {
        handlers[path] = handler
    }

    /** How many requests have hit [path] so far. */
    fun callsTo(path: String): Int = callCounts[path] ?: 0

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath
        callCounts[path] = (callCounts[path] ?: 0) + 1
        val (status, body) = handlers[path]?.invoke(request)
            ?: return Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(404)
                .message("Not stubbed")
                .body("".toResponseBody("text/plain".toMediaType()))
                .build()
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message(if (status in 200..299) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }
}
