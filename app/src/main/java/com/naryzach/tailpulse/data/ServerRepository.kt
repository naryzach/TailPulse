package com.naryzach.tailpulse.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "tailpulse_config")

class ServerRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val SERVERS_KEY = stringPreferencesKey("servers_list_json")
    private val TAILSCALE_API_KEY = stringPreferencesKey("tailscale_api_key")
    private val TAILSCALE_TAILNET = stringPreferencesKey("tailscale_tailnet")

    // Clean initial state: ZERO hardcoded servers
    val serversFlow: Flow<List<ServerNode>> = context.dataStore.data.map { prefs ->
        val rawJson = prefs[SERVERS_KEY]
        if (rawJson.isNullOrBlank()) {
            emptyList()
        } else {
            try {
                json.decodeFromString<List<ServerNode>>(rawJson)
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    val tailscaleApiKeyFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[TAILSCALE_API_KEY].orEmpty()
    }

    val tailscaleTailnetFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[TAILSCALE_TAILNET].orEmpty()
    }

    suspend fun getServers(): List<ServerNode> {
        return serversFlow.first()
    }

    suspend fun saveServer(server: ServerNode) {
        val current = getServers().toMutableList()
        val index = current.indexOfFirst { it.id == server.id || (server.host.isNotBlank() && it.host == server.host) }
        if (index >= 0) {
            current[index] = server
        } else {
            current.add(server.copy(id = if (server.id.isBlank()) UUID.randomUUID().toString() else server.id))
        }
        persistServers(current)
    }

    suspend fun deleteServer(serverId: String) {
        val current = getServers().filterNot { it.id == serverId }
        persistServers(current)
    }

    suspend fun toggleServer(serverId: String) {
        val current = getServers().map {
            if (it.id == serverId) it.copy(isEnabled = !it.isEnabled) else it
        }
        persistServers(current)
    }

    suspend fun setTailscaleConfig(apiKey: String, tailnet: String) {
        context.dataStore.edit { prefs ->
            prefs[TAILSCALE_API_KEY] = apiKey.trim()
            prefs[TAILSCALE_TAILNET] = tailnet.trim()
        }
    }

    private suspend fun persistServers(list: List<ServerNode>) {
        context.dataStore.edit { prefs ->
            prefs[SERVERS_KEY] = json.encodeToString(list)
        }
    }
}
