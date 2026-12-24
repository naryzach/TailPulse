package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.address
import com.naryzach.tailpulse.data.addressAndPort
import com.naryzach.tailpulse.data.parseHostAddress
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Why a server gave no numbers, in words for the person using the app. */
class ServerException(
    message: String,
    /** The HTTP status, if the server answered at all. */
    val code: Int? = null,
    cause: Throwable? = null
) : IOException(message, cause)

/** Texts copied from a chat or a web page can bring invisible characters along, which cannot be sent. */
fun headerSafe(token: String): String =
    if (token.all { it in '!'..'~' }) token
    else throw ServerException("The token contains a space or another character that does not belong there. Copy it again.")

/** Whether the other computer said that nobody listens on this port. That means it is on. */
fun isRefused(e: Throwable): Boolean =
    generateSequence(e) { it.cause }.take(5).any { it is ConnectException && it.message.orEmpty().contains("refused", ignoreCase = true) }

fun explain(e: Throwable, server: ServerNode): ServerException {
    if (e is ServerException) return e
    val where = server.addressAndPort
    val text = when {
        parseHostAddress(server.host) == null || server.port !in 1..65535 -> "\"$where\" is not a valid address. Edit the server."
        isRefused(e) && server.connectionMode == ConnectionMode.PULSE_AGENT ->
            "${server.address} is on, but the TailPulse agent does not answer on port ${server.port}."
        isRefused(e) -> "${server.address} is on, but nothing answers on port ${server.port}."
        e is UnknownHostException -> "\"${server.address}\" was not found. Check the name, and that Tailscale is connected on this phone."
        e is SocketTimeoutException || e is ConnectException || e is NoRouteToHostException ->
            "No answer from $where. Check that the computer is on, and that Tailscale is connected on both sides."
        e is SSLException && !server.allowSelfSignedSsl ->
            "The certificate of $where is not trusted. If it is your own server, allow self-signed certificates for it."
        e is SSLException -> "No secure connection to $where. Check the port."
        e is SerializationException || e is IllegalArgumentException -> {
            val expected = if (server.connectionMode == ConnectionMode.PROXMOX_API) "a Proxmox server" else "the TailPulse agent"
            "$where answered, but not like $expected. Check the address and the port."
        }
        else -> "The connection to $where failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
    }
    return ServerException(text, cause = e)
}
