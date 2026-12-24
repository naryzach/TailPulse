package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.data.TailscaleDevicesResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException

class TailscaleService(private val api: HttpUrl = "https://api.tailscale.com/api/v2/".toHttpUrl()) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun fetchTailnetDevices(apiKey: String, tailnet: String): Result<List<TailscaleDevice>> = withContext(Dispatchers.IO) {
        try {
            val key = headerSafe(apiKey.trim().trim('"', '\''))
            val name = tailnet.trim().trim('"', '\'')
            // "-" is the tailnet that the key belongs to. That is also right if the name was not typed exactly.
            Result.success(devices(name.ifEmpty { "-" }, key) ?: devices("-", key).orEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (e: ServerException) {
            Result.failure(e)
        } catch (e: SerializationException) {
            Result.failure(ServerException("The answer from Tailscale could not be read.", cause = e))
        } catch (e: IOException) {
            Result.failure(ServerException("No connection to api.tailscale.com. Check the internet connection.", cause = e))
        }
    }

    /** Null if there is no tailnet with this name. */
    private fun devices(tailnet: String, key: String): List<TailscaleDevice>? {
        val url = api.newBuilder().addPathSegment("tailnet").addPathSegment(tailnet).addPathSegment("devices").build()
        val request = Request.Builder().url(url).header("Authorization", "Bearer $key").build()
        return NetworkClientFactory.standardClient.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> json.decodeFromString<TailscaleDevicesResponse>(response.body?.string().orEmpty()).devices
                response.code == 401 -> throw ServerException("Tailscale did not accept the API key. It may have expired.", 401)
                (response.code == 404 || response.code == 403) && tailnet != "-" -> null
                response.code == 403 -> throw ServerException("This API key may not list the devices.", 403)
                else -> throw ServerException("Tailscale answered with an error (HTTP ${response.code}).", response.code)
            }
        }
    }
}
