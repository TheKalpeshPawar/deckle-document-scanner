package com.thekalpeshpawar.documentscanner.core.drive.auth

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.ktor.http.parseQueryString
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlinx.coroutines.CompletableDeferred

/** Receives Google's answer from the browser on a free port of this computer. */
internal class LoopbackReceiver(private val state: String) : AutoCloseable {
    private val reply = CompletableDeferred<SignInReply>()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 0), 0)

    /** Address the browser is sent to, for example `http://127.0.0.1:41233`. */
    val redirectUri: String = "http://127.0.0.1:${server.address.port}"

    init {
        server.createContext("/", ::handle)
        server.start()
    }

    /** Waits for the answer that belongs to [state]. */
    suspend fun await(): SignInReply = reply.await()

    override fun close() = server.stop(0)

    private fun handle(exchange: HttpExchange) = exchange.use {
        val query = parseQueryString(exchange.requestURI.rawQuery.orEmpty())
        val code = query["code"]
        val error = query["error"]
        val answer = when {
            query["state"] != state -> null
            code != null -> SignInReply.Code(code)
            error != null -> SignInReply.Refused(error)
            else -> null
        }
        val page = PAGE.encodeToByteArray()
        exchange.responseHeaders["Content-Type"] = "text/html; charset=utf-8"
        if (answer == null) {
            exchange.sendResponseHeaders(404, -1)
        } else {
            exchange.sendResponseHeaders(200, page.size.toLong())
            exchange.responseBody.write(page)
            exchange.responseBody.close()
            reply.complete(answer)
        }
    }

    private companion object {
        /** Page shown in the browser after Google's answer. */
        const val PAGE = "<!doctype html><title>Deckle</title>" +
            "<p style=\"font:18px sans-serif;margin:3em\">You can close this page and return to Deckle.</p>"
    }
}

/** Google's answer to a sign-in. */
internal sealed interface SignInReply {
    /** The user agreed; [value] can be exchanged for tokens once. */
    data class Code(val value: String) : SignInReply

    /** The sign-in ended without agreement for [reason], for example `"access_denied"`. */
    data class Refused(val reason: String) : SignInReply
}
