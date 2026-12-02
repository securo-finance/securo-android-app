package com.usesecuro.feature.workspaces.repository

import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import com.usesecuro.core.common.session.WorkspaceCaches
import com.usesecuro.core.common.session.WorkspaceTarget
import com.usesecuro.core.datastore.WorkspacesCacheDataSource
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.session.SessionDataOwner
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.core.testing.security.InMemoryVaultKeyProvider
import com.usesecuro.core.testing.sync.FakeSyncStatus
import com.usesecuro.feature.workspaces.data.remote.WorkspacesRemoteDataSource
import com.usesecuro.feature.workspaces.repositoryapi.InviteResult
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesError
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesResult
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Workspaces the server no longer lists lose their cache; against a local HTTPS server. */
class OfflineFirstWorkspacesRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val securo = FakeSecuro()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val caches = FakeCaches()
    private val syncStatus = FakeSyncStatus()
    private var syncRequests = 0
    private val owner = object : SessionDataOwner {
        override var userId: String? = null
        override var workspaceId: String? = null
        override var defaultWorkspaceId: String? = null
    }
    private lateinit var sessionManager: SessionManager
    private lateinit var repository: OfflineFirstWorkspacesRepository

    @Before
    fun setUp() {
        server.dispatcher = securo
        server.start()
        val certificate = HeldCertificate.Builder().signedBy(deviceCa).addSubjectAlternativeName(server.hostName).build()
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate, deviceCa.certificate).build().sslSocketFactory())
        sessionManager = SessionManager(
            vault = TokenVault(InMemoryVaultKeyProvider(), folder.newFile(), Dispatchers.Unconfined),
            clock = { 0 },
            appScope = TestScope(),
            dataCleaners = emptySet(),
            dataOwner = owner,
        )
        val json = Json { ignoreUnknownKeys = true }
        val trust = HandshakeCertificates.Builder().addTrustedCertificate(deviceCa.certificate).build()
        val remote = WorkspacesRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, sessionManager),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
        val cache = InMemoryCache()
        val requester = object : SyncRequester {
            override fun requestSync() {
                syncRequests++
            }

            override fun schedulePeriodicSync() = Unit
        }
        repository = OfflineFirstWorkspacesRepository(remote, sessionManager, ActiveWorkspaceStore(cache), requester, syncStatus, caches, cache)
    }

    @After
    fun tearDown() = server.close()

    private suspend fun signInTo(workspace: String) {
        sessionManager.signIn(TOKEN)
        sessionManager.rememberDefaultWorkspace("personal")
        sessionManager.switchWorkspace(workspace)
    }

    @Test
    fun securo024InvitesInsteadOfAdding() = runTest {
        signInTo("family")
        securo.invitationLink = "https://securo.example/invite/abc"

        val result = repository.invite("family", " ana@example.com ", WorkspaceRole.EDITOR)

        val invited = (result as WorkspacesResult.Success).value as InviteResult.Invited
        assertEquals("ana@example.com", invited.invitation.email)
        assertEquals("https://securo.example/invite/abc", invited.invitation.link)
        assertEquals(1_796_724_000_000L, invited.invitation.expiresAtEpochMillis)
        assertEquals("""{"email":"ana@example.com","role":"editor"}""", securo.requests.last().body?.utf8())
        assertTrue(securo.requests.none { it.url.encodedPath.endsWith("/members") })
    }

    @Test
    fun anOlderServerAddsTheMemberAsBefore() = runTest {
        signInTo("family")
        securo.hasInvitations = false

        val result = repository.invite("family", "ana@example.com", WorkspaceRole.EDITOR)

        assertEquals(WorkspacesResult.Success(InviteResult.Added), result)
        assertEquals("/api/workspaces/family/members", securo.requests.last().url.encodedPath)
        assertEquals(WorkspacesResult.Success(null), repository.invitations("family"))
    }

    @Test
    fun aMissingWorkspaceIsNotTakenForAnOlderServer() = runTest {
        signInTo("family")

        val result = repository.invite("gone", "ana@example.com", WorkspaceRole.EDITOR)

        assertEquals(WorkspacesError.NOT_FOUND, (result as WorkspacesResult.Failure).error)
        assertEquals("Workspace not found", result.message)
        assertTrue(securo.requests.none { it.url.encodedPath.endsWith("/members") })
    }

    @Test
    fun pendingInvitationsAreListed() = runTest {
        signInTo("family")

        val invitations = (repository.invitations("family") as WorkspacesResult.Success).value

        assertEquals(listOf("ana@example.com"), invitations?.map { it.email })
        assertNull(invitations?.single()?.link)
    }

    @Test
    fun aSuspendedWorkspaceIsReadOnly() = runTest {
        signInTo("family")
        securo.members = listOf("personal", "club")

        val list = (repository.workspaces() as WorkspacesResult.Success).value.first

        assertEquals(listOf(false, true), list.map { it.isSuspended })
        assertEquals(listOf(true, false), list.map { it.canWrite })
    }

    @Test
    fun aWorkspaceTheUserWasRemovedFromLosesItsCache() = runTest {
        signInTo("family")
        caches.onDevice += setOf("family", "club")

        repository.workspaces()

        assertEquals(listOf("club"), caches.forgotten)
        assertEquals("family", sessionManager.workspaceId.value)
    }

    @Test
    fun removedFromTheActiveWorkspaceGoesBackToTheDefaultFirst() = runTest {
        signInTo("club")
        caches.onDevice += setOf("family", "club")
        caches.active = { sessionManager.activeTarget() }

        val result = repository.workspaces()

        assertEquals("personal", sessionManager.workspaceId.value)
        assertEquals(WorkspacesResult.Success(listOf("personal", "family") to "personal"), result.mapToIds())
        // The removed workspace wasn't active any more when its cache went.
        assertEquals(listOf("club"), caches.forgotten)
        assertEquals(WorkspaceTarget("personal", database = null), caches.activeWhenForgotten.single())
        // The default was asked without naming the removed workspace.
        assertNull(securo.requests.single { it.url.encodedPath == "/api/workspaces/current" }.headers["X-Workspace-Id"])
        assertEquals(1, syncRequests)
    }

    @Test
    fun aFailedListForgetsNothing() = runTest {
        signInTo("family")
        caches.onDevice += setOf("family", "club")
        securo.listFails = true

        repository.workspaces()

        assertEquals(emptyList<String>(), caches.forgotten)
    }

    @Test
    fun anEmptyListForgetsNothing() = runTest {
        signInTo("family")
        caches.onDevice += setOf("family", "club")
        securo.members = emptyList()

        repository.workspaces()

        assertEquals(emptyList<String>(), caches.forgotten)
    }

    @Test
    fun whileASyncRunsTheListLeavesTheCachesAloneAndTheSyncLeavesOnceItEnds() = runTest {
        signInTo("club")
        caches.onDevice += setOf("family", "club")
        syncStatus.syncing = true

        repository.workspaces()

        assertEquals(emptyList<String>(), caches.forgotten)
        assertEquals("club", sessionManager.workspaceId.value)
        // A pass is asked for: it leaves when it ends, even if what ran was only a screen's download.
        assertEquals(1, syncRequests)

        syncStatus.syncing = false
        repository.leaveIfRemoved()

        assertEquals("personal", sessionManager.workspaceId.value)
        assertEquals(listOf("club"), caches.forgotten)
        assertEquals(2, syncRequests)
    }

    @Test
    fun removedFromTheActiveWorkspaceDuringAPassLeavesWhenThePassEnds() = runTest {
        signInTo("club")
        syncStatus.syncing = true

        assertEquals(setOf("personal", "family"), repository.workspaceIds())
        assertEquals("club", sessionManager.workspaceId.value)

        syncStatus.syncing = false
        repository.leaveIfRemoved()

        assertEquals("personal", sessionManager.workspaceId.value)
        assertEquals("personal", repository.activeWorkspace.value?.workspace?.id)
        assertEquals(1, syncRequests)
        // Asked without naming the removed workspace.
        assertNull(securo.requests.single { it.url.encodedPath == "/api/workspaces/current" }.headers["X-Workspace-Id"])

        // Done: the next pass asks nothing.
        val asked = securo.requests.size
        repository.leaveIfRemoved()
        assertEquals(asked, securo.requests.size)
    }

    @Test
    fun addedBackBeforeThePassEndsStaysPut() = runTest {
        signInTo("club")
        syncStatus.syncing = true
        repository.workspaceIds()

        securo.members = listOf("personal", "family", "club")
        syncStatus.syncing = false
        repository.leaveIfRemoved()

        assertEquals("club", sessionManager.workspaceId.value)
        assertEquals(0, syncRequests)
    }

    @Test
    fun withNothingNotedTheSyncAsksNothingAfterAPass() = runTest {
        signInTo("family")

        repository.leaveIfRemoved()

        assertTrue(securo.requests.isEmpty())
    }

    @Test
    fun switchingWhileASyncRunsIsRefused() = runTest {
        signInTo("family")
        syncStatus.syncing = true

        assertEquals(WorkspacesResult.Failure(WorkspacesError.SYNCING), repository.switchTo("personal"))
        assertEquals("family", sessionManager.workspaceId.value)

        syncStatus.syncing = false
        assertEquals(WorkspacesResult.Success(Unit), repository.switchTo("personal"))
        assertEquals("personal", sessionManager.workspaceId.value)
    }

    @Test
    fun theSyncGetsTheMembershipAndDropsWorkspacesTheUserLost() = runTest {
        signInTo("family")
        caches.onDevice += setOf("family", "club")
        syncStatus.syncing = true

        assertEquals(setOf("personal", "family"), repository.workspaceIds())
        assertEquals(listOf("club"), caches.forgotten)
    }

    @Test
    fun withoutTheListTheSyncGetsNoMembership() = runTest {
        signInTo("family")
        securo.listFails = true

        assertNull(repository.workspaceIds())
    }

    @Test
    fun signedOutTheSyncAsksNothing() = runTest {
        assertNull(repository.workspaceIds())
        assertTrue(securo.requests.isEmpty())
    }

    private fun WorkspacesResult<Pair<List<Workspace>, String>>.mapToIds() =
        when (this) {
            is WorkspacesResult.Success -> WorkspacesResult.Success(value.first.map { it.id } to value.second)
            is WorkspacesResult.Failure -> this
        }

    private class FakeSecuro : Dispatcher() {
        var members = listOf("personal", "family")
        var listFails = false

        /** Securo 0.24 has invitations; an older server adds members directly. */
        var hasInvitations = true

        /** `null`: the server emails invitations. */
        var invitationLink: String? = null
        val requests = CopyOnWriteArrayList<RecordedRequest>()

        override fun dispatch(request: RecordedRequest): MockResponse {
            requests += request
            val path = request.url.encodedPath
            if (path == "/api/workspaces/gone/invitations") return MockResponse(code = 404, body = """{"detail":"Workspace not found"}""")
            if (path.endsWith("/invitations")) {
                if (!hasInvitations) return MockResponse(code = 404, body = """{"detail":"Not Found"}""")
                val link = invitationLink?.let { "\"$it\"" } ?: "null"
                val invitation = """{"id":"inv-1","email":"ana@example.com","role":"editor","created_at":"2026-12-01T10:00:00Z","expires_at":"2026-12-08T10:00:00Z","link":$link}"""
                return if (request.method == "POST") MockResponse(code = 201, body = invitation) else MockResponse(body = "[$invitation]")
            }
            if (path.endsWith("/members") && request.method == "POST") {
                return if (hasInvitations) {
                    MockResponse(code = 405, body = """{"detail":"Method Not Allowed"}""")
                } else {
                    MockResponse(code = 201, body = """{"user_id":"u2","email":"ana@example.com","role":"editor"}""")
                }
            }
            return when (path) {
                "/api/workspaces" -> if (listFails) {
                    MockResponse(code = 500)
                } else {
                    MockResponse(body = members.joinToString(",", "[", "]") { workspace(it) })
                }
                "/api/workspaces/current" -> MockResponse(body = workspace("personal"))
                else -> MockResponse(code = 404)
            }
        }

        /** Securo 0.24 sends a status; "club" is suspended. */
        private fun workspace(id: String) =
            """{"id":"$id","name":"$id","default_currency":"USD","role":"owner","status":"${if (id == "club") "suspended" else "active"}"}"""
    }

    private class FakeCaches : WorkspaceCaches {
        val onDevice = mutableSetOf<String>()
        val forgotten = mutableListOf<String>()
        val activeWhenForgotten = mutableListOf<WorkspaceTarget>()
        var active: () -> WorkspaceTarget? = { null }

        override suspend fun forget(workspaceId: String) {
            forgotten += workspaceId
            active()?.let { activeWhenForgotten += it }
        }

        override suspend fun onDevice(): Set<String> = onDevice

        override suspend fun elsewhere(): List<WorkspaceTarget> = emptyList()

        override suspend fun waitingToSend(): List<WorkspaceTarget> = emptyList()
    }

    private class InMemoryCache : WorkspacesCacheDataSource {
        private var json: String? = null

        override suspend fun read(): String? = json

        override suspend fun write(json: String?) {
            this.json = json
        }
    }

    private companion object {
        val TOKEN: String = listOf(
            """{"alg":"HS256","typ":"JWT"}""",
            """{"sub":"user-1","exp":4102444800}""",
        ).joinToString(".") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray()) } + ".sig"
    }
}
