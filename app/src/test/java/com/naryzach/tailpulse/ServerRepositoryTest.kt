package com.naryzach.tailpulse

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.naryzach.tailpulse.data.KeystoreCipher
import com.naryzach.tailpulse.data.SecretCipher
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerRepository
import com.naryzach.tailpulse.data.ServerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.GeneralSecurityException

/** Turns the text around, which is enough to see what was "encrypted". */
class MirrorCipher : SecretCipher {
    var isBroken = false
    override fun encrypt(plain: String) = plain.reversed()
    override fun decrypt(encrypted: String) = if (isBroken) throw GeneralSecurityException("no key") else encrypted.reversed()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServerRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val store: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "test.preferences_pb") }
    }
    private val cipher = MirrorCipher()
    private val repository by lazy { ServerRepository(store, cipher) }
    private val serversKey = stringPreferencesKey("servers_list_json")

    @After
    fun close() = scope.cancel()

    private fun node(id: String, name: String = id, secret: String = "") =
        ServerNode(id = id, name = name, type = ServerType.PROXMOX, host = "$id.example", tokenSecret = secret)

    private fun saved() = runBlocking { store.data.first()[serversKey].orEmpty() }
    private fun servers() = runBlocking { repository.serversFlow.first() }
    private fun write(json: String) = runBlocking { store.edit { it[serversKey] = json } }

    @Test
    fun secretsAreNotSavedAsPlainText() = runBlocking {
        repository.saveServer(node("a", secret = "abc-123").copy(pvePassword = "hunter2"))
        repository.setTailscaleConfig(" tskey-api-9 ", " example.ts.net ")
        val file = File(folder.root, "test.preferences_pb").readText(Charsets.ISO_8859_1)
        listOf("abc-123", "hunter2", "tskey-api-9").forEach { assertFalse(it, it in file) }
        assertEquals("abc-123" to "hunter2", servers().single().let { it.tokenSecret to it.pvePassword })
        assertEquals("tskey-api-9", repository.tailscaleApiKeyFlow.first())
        assertEquals("example.ts.net", repository.tailscaleTailnetFlow.first())
    }

    @Test
    fun savingChangesOnlyTheServerWithTheSameId() = runBlocking {
        listOf("a", "b", "c").forEach { repository.saveServer(node(it)) }
        repository.saveServer(node("b", name = "New name").copy(host = "a.example"))
        assertEquals(listOf("a", "New name", "c"), servers().map { it.name })
        repository.deleteServer("a")
        assertEquals(listOf("b", "c"), servers().map { it.id })
    }

    @Test
    fun aNewServerGetsAnIdOfItsOwn() = runBlocking {
        repository.saveServer(node("", name = "one"))
        repository.saveServer(node("", name = "two"))
        assertEquals(listOf("one", "two"), servers().map { it.name })
        assertEquals(2, servers().map { it.id }.filter { it.isNotBlank() }.toSet().size)
    }

    @Test
    fun anEntryThatCannotBeReadIsKept() = runBlocking {
        write("""[{"id":"future","name":"From a newer version","type":"TOASTER","host":"t"},{"id":"a","name":"a","type":"LINUX","host":"a"}]""")
        assertEquals(listOf("a"), servers().map { it.id })
        repository.saveServer(node("b"))
        assertTrue("TOASTER" in saved())
        assertEquals(listOf("a", "b"), servers().map { it.id })
    }

    @Test
    fun secretsOfOlderVersionsAreEncryptedLater() = runBlocking {
        write("""[{"id":"a","name":"a","type":"PROXMOX","host":"a","tokenSecret":"plain-1","sshPassword":"plain-2"}]""")
        store.edit { it[stringPreferencesKey("tailscale_api_key")] = "plain-3" }
        assertEquals("plain-1", servers().single().tokenSecret)
        repository.encryptOldSecrets()
        assertFalse(store.data.first().asMap().values.any { "plain" in it.toString() })
        assertEquals("plain-1" to "plain-2", servers().single().let { it.tokenSecret to it.sshPassword })
        assertEquals("plain-3", repository.tailscaleApiKeyFlow.first())

        val once = saved()
        repository.encryptOldSecrets()
        assertEquals(once, saved())
    }

    @Test
    fun aKeyThatIsMissingForAMomentCostsNoSecrets() = runBlocking {
        repository.saveServer(node("a", secret = "abc-123"))
        cipher.isBroken = true
        assertEquals("", ServerRepository(store, cipher).serversFlow.first().single().tokenSecret)
        repository.saveServer(node("b"))
        cipher.isBroken = false
        assertEquals("abc-123", ServerRepository(store, cipher).serversFlow.first().first().tokenSecret)
    }

    @Test
    fun theKeyOfThePhoneEncryptsAndDecrypts() {
        FakeKeyStore.install()
        val once = KeystoreCipher().encrypt("käse & 1234")
        assertNotEquals(once, KeystoreCipher().encrypt("käse & 1234"))
        assertEquals("käse & 1234", KeystoreCipher().decrypt(once))
        assertThrows(GeneralSecurityException::class.java) { KeystoreCipher().decrypt(once.replaceFirstChar { if (it == 'A') 'B' else 'A' }) }
    }

    @Test
    fun nonsenseInTheFileDoesNotStopTheApp() = runBlocking {
        listOf("", "{", "null", "{}", """[1,"a",null]""", """[{"id":"a"}]""").forEach {
            write(it)
            assertEquals(it, emptyList<ServerNode>(), servers())
        }
        write("""[{"id":"a","name":"1","type":"LINUX","host":"a"},{"id":"a","name":"2","type":"LINUX","host":"a"}]""")
        assertEquals(listOf("1"), servers().map { it.name })
    }
}
