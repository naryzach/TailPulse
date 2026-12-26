package com.naryzach.tailpulse.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.util.UUID

private val Context.dataStore by preferencesDataStore(
    name = "tailpulse_config",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/**
 * The servers and the Tailscale key. Tokens, passwords and keys are encrypted.
 *
 * Every change is made to the saved text itself, one server at a time. An entry that this version cannot read, or a
 * secret that cannot be decrypted right now, stays as it is when another server is changed.
 */
class ServerRepository(private val store: DataStore<Preferences>, private val cipher: SecretCipher) {
    constructor(context: Context) : this(context.applicationContext.dataStore, KeystoreCipher())

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

    private val preferences = store.data.catch { e ->
        if (e !is IOException) throw e
        Log.w(TAG, "The settings cannot be read", e)
        emit(emptyPreferences())
    }

    val serversFlow: Flow<List<ServerNode>> = preferences.map { it[SERVERS].orEmpty() }.distinctUntilChanged()
        .map { saved ->
            rows(saved).mapNotNull { row ->
                runCatching { json.decodeFromJsonElement<ServerNode>(row.mapSecrets(::open)) }.getOrNull()
            }.distinctBy { it.id }
        }
        .flowOn(Dispatchers.Default)

    val tailscaleApiKeyFlow: Flow<String> = preferences.map { open(it[TAILSCALE_KEY].orEmpty()) }.flowOn(Dispatchers.Default)

    val tailscaleTailnetFlow: Flow<String> = preferences.map { it[TAILSCALE_TAILNET].orEmpty() }

    /** Changes the server with the same id, or adds it. */
    suspend fun saveServer(server: ServerNode) {
        val saved = server.copy(id = server.id.ifBlank { UUID.randomUUID().toString() })
        change { rows ->
            val row = json.encodeToJsonElement(saved).jsonObject.mapSecrets(::seal)
            val index = rows.indexOfFirst { it.id == saved.id }
            val others = rows.filterNot { it.id == saved.id }
            if (index < 0) others + row else others.take(index) + row + others.drop(index)
        }
    }

    suspend fun deleteServer(serverId: String) = change { rows -> rows.filterNot { it.id == serverId } }

    suspend fun setTailscaleConfig(apiKey: String, tailnet: String) {
        withContext(Dispatchers.Default) {
            store.edit { prefs ->
                prefs[TAILSCALE_KEY] = seal(apiKey.trim())
                prefs[TAILSCALE_TAILNET] = tailnet.trim()
            }
        }
    }

    /** Older versions saved the secrets as plain text. */
    suspend fun encryptOldSecrets() {
        withContext(Dispatchers.Default) {
            store.edit { prefs ->
                prefs[SERVERS]?.let { saved ->
                    val rows = rows(saved)
                    val sealed = rows.map { it.mapSecrets(::seal) }
                    if (sealed != rows) prefs[SERVERS] = JsonArray(sealed).toString()
                }
                prefs[TAILSCALE_KEY]?.let { if (seal(it) != it) prefs[TAILSCALE_KEY] = seal(it) }
            }
        }
    }

    private suspend fun change(change: (List<JsonObject>) -> List<JsonObject>) {
        withContext(Dispatchers.Default) {
            store.edit { prefs -> prefs[SERVERS] = JsonArray(change(rows(prefs[SERVERS].orEmpty()))).toString() }
        }
    }

    private fun rows(saved: String): List<JsonObject> =
        runCatching { (json.parseToJsonElement(saved) as JsonArray).filterIsInstance<JsonObject>() }.getOrDefault(emptyList())

    private val JsonObject.id: String? get() = (this["id"] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.mapSecrets(change: (String) -> String) = JsonObject(mapValues { (name, value: JsonElement) ->
        val secret = (value as? JsonPrimitive)?.contentOrNull
        if (name in SECRETS && !secret.isNullOrEmpty()) JsonPrimitive(change(secret)) else value
    })

    private fun seal(secret: String): String =
        if (secret.isEmpty() || secret.startsWith(SEALED)) secret else SEALED + cipher.encrypt(secret)

    /** Empty if it was encrypted on another phone. */
    private fun open(secret: String): String {
        if (!secret.startsWith(SEALED)) return secret
        return try {
            cipher.decrypt(secret.removePrefix(SEALED))
        } catch (e: Exception) {
            Log.w(TAG, "A secret cannot be decrypted", e)
            ""
        }
    }

    private companion object {
        const val TAG = "ServerRepository"
        const val SEALED = "encrypted:"
        val SECRETS = setOf("tokenSecret", "pvePassword", "sshPrivateKey", "sshPassword")
        val SERVERS = stringPreferencesKey("servers_list_json")
        val TAILSCALE_KEY = stringPreferencesKey("tailscale_api_key")
        val TAILSCALE_TAILNET = stringPreferencesKey("tailscale_tailnet")
    }
}
