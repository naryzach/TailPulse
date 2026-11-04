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

    private val defaultServers = listOf(
        ServerNode(
            id = "pve-default",
            name = "Proxmox VE (Homelab)",
            type = ServerType.PROXMOX,
            host = "100.64.0.124",
            port = 8006,
            authType = AuthType.PROXMOX_TOKEN,
            tokenUser = "root@pam!tailpulse",
            tokenSecret = "",
            pveNodeName = "pve",
            allowSelfSignedSsl = true,
            refreshIntervalSec = 5
        ),
        ServerNode(
            id = "mac-m4-default",
            name = "Mac Mini M4",
            type = ServerType.MACOS_PULSE,
            host = "100.64.0.18",
            port = 9190,
            authType = AuthType.NONE,
            allowSelfSignedSsl = true,
            refreshIntervalSec = 5
        ),
        ServerNode(
            id = "docker-default",
            name = "Docker Host (Debian)",
            type = ServerType.LINUX_PULSE,
            host = "100.64.0.59",
            port = 9190,
            authType = AuthType.NONE,
            allowSelfSignedSsl = true,
            refreshIntervalSec = 5
        )
    )

    val serversFlow: Flow<List<ServerNode>> = context.dataStore.data.map { prefs ->
        val rawJson = prefs[SERVERS_KEY]
        if (rawJson.isNullOrBlank()) {
            defaultServers
        } else {
            try {
                json.decodeFromString<List<ServerNode>>(rawJson)
            } catch (e: Exception) {
                defaultServers
            }
        }
    }

    suspend fun getServers(): List<ServerNode> {
        return serversFlow.first()
    }

    suspend fun saveServer(server: ServerNode) {
        val current = getServers().toMutableList()
        val index = current.indexOfFirst { it.id == server.id }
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

    private suspend fun persistServers(list: List<ServerNode>) {
        context.dataStore.edit { prefs ->
            prefs[SERVERS_KEY] = json.encodeToString(list)
        }
    }
}
