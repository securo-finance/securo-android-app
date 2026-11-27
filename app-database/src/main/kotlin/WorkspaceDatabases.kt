package com.usesecuro.appdatabase

import android.content.Context
import androidx.room.Room
import dagger.hilt.android.qualifiers.ApplicationContext
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.WorkspaceCaches
import com.usesecuro.core.common.session.WorkspaceTarget
import com.usesecuro.core.database.DatabasePassphrase
import com.usesecuro.core.files.EncryptedFileStore
import com.usesecuro.core.session.SessionManager
import com.usesecuro.appdatabase.di.LazyPassphraseOpenHelperFactory

/**
 * One SQLCipher database per workspace, so every workspace the user opened stays on the device
 * (switching works offline and keeps each one's pending changes). The default workspace keeps the
 * original `securo.db`; any other has `securo-<id>.db`. Every DAO the app injects forwards to the
 * active workspace's database ([dao]), so features never see which file they use; a coroutine
 * pinned to another workspace ([PinnedWorkspace], the sync pushing it) uses that one's instead.
 */
@Singleton
internal class WorkspaceDatabases @Inject constructor(
    @ApplicationContext private val context: Context,
    private val passphrase: DatabasePassphrase,
    // Lazy: SessionManager takes every SessionDataCleaner, this database's included.
    private val session: dagger.Lazy<SessionManager>,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
    /** Files kept per workspace database (attachments waiting to upload) go with its cache. */
    private val files: EncryptedFileStore,
) : WorkspaceCaches {
    private val open = ConcurrentHashMap<String, SecuroDatabase>()

    /** The active workspace's database, following switches. */
    val current: Flow<SecuroDatabase>
        get() = session.get().workspaceDatabase.map { databaseFor(it) }.distinctUntilChanged()

    /** The active workspace's database, or the pinned one's (whose `null` is `securo.db`, not "the active one"). */
    fun active(): SecuroDatabase {
        val pinned = PinnedWorkspace.current()
        return databaseFor(if (pinned != null) pinned.database else session.get().workspaceDatabase.value)
    }

    /** Sign-out and "Clear cached data": every workspace's cache goes. */
    suspend fun clearAll() = withContext(ioDispatcher) {
        open.values.forEach { it.clearAllTables() }
        context.databaseList()
            .filter { it.startsWith(PREFIX) && it.endsWith(SUFFIX) && it !in open.keys }
            .forEach(context::deleteDatabase)
    }

    /**
     * The user no longer has [workspaceId] (archived, or removed from it): its cache goes, with any
     * change not sent yet (the server would refuse it now) and the files it kept. Never the active
     * workspace's, and never `securo.db` (no id names it).
     */
    override suspend fun forget(workspaceId: String) = withContext(ioDispatcher) {
        val name = nameFor(workspaceId)
        if (name == nameFor(session.get().workspaceDatabase.value)) return@withContext
        open.remove(name)?.close()
        context.deleteDatabase(name)
        files.deleteFolder(EncryptedFileStore.workspaceFolder(workspaceId))
    }

    override suspend fun onDevice(): Set<String> = withContext(ioDispatcher) {
        context.databaseList().mapNotNull(::workspaceOfFile).toSet()
    }

    /** The other workspaces' databases on the device (`securo.db` too, once its workspace is known). */
    override suspend fun elsewhere(): List<WorkspaceTarget> = withContext(ioDispatcher) {
        val session = session.get()
        val active = session.workspaceDatabase.value
        val files = context.databaseList().toSet()
        val workspaces: List<String?> = files.mapNotNull(::workspaceOfFile)
        val databases = if ("$PREFIX$SUFFIX" in files) listOf(null) + workspaces else workspaces
        databases
            .filter { it != active }
            .mapNotNull { database -> session.targetFor(database) }
    }

    /** [elsewhere]'s databases that hold rows waiting to be sent: any table's `syncState` still `PENDING_*`. */
    override suspend fun waitingToSend(): List<WorkspaceTarget> = elsewhere().filter { target ->
        withContext(ioDispatcher) { hasPendingChanges(databaseFor(target.database)) }
    }

    private fun hasPendingChanges(database: SecuroDatabase): Boolean {
        val sqlite = database.openHelper.readableDatabase
        val tables = sqlite.query(SYNCED_TABLES).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        return tables.any { table ->
            sqlite.query("SELECT EXISTS(SELECT 1 FROM `$table` WHERE syncState LIKE 'PENDING%')").use { cursor ->
                cursor.moveToFirst() && cursor.getInt(0) == 1
            }
        }
    }

    private fun databaseFor(workspace: String?): SecuroDatabase =
        open.computeIfAbsent(nameFor(workspace)) { name -> build(name) }

    private fun build(name: String): SecuroDatabase = Room.databaseBuilder(context, SecuroDatabase::class.java, name)
        // Room opens the database lazily, on its query threads, so the Keystore call that
        // unwraps the key (and a one-time re-key of an older database) never runs on the main thread.
        .openHelperFactory(LazyPassphraseOpenHelperFactory { file -> passphrase.keyFor(file) })
        // QA only: a new schema version (or an older build installed over a newer one) wipes the
        // cache instead of migrating it. Local changes not synced yet are lost with it.
        // This one call covers downgrades too; adding fallbackToDestructiveMigrationOnDowngrade()
        // after it would make upgrades require migrations again.
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

    private fun nameFor(workspace: String?): String = if (workspace == null) "$PREFIX$SUFFIX" else "$PREFIX-$workspace$SUFFIX"

    internal companion object {
        const val PREFIX = "securo"
        const val SUFFIX = ".db"

        /** Every table with a `syncState` column (offline-first entities). */
        private const val SYNCED_TABLES = "SELECT m.name FROM sqlite_master m, pragma_table_info(m.name) c " +
            "WHERE m.type = 'table' AND c.name = 'syncState'"

        /** The workspace a database file belongs to: `securo-<id>.db`; `null` for `securo.db` and other files (journals too). */
        fun workspaceOfFile(name: String): String? =
            name.removePrefix("$PREFIX-").takeIf { it != name && name.endsWith(SUFFIX) }
                ?.removeSuffix(SUFFIX)?.takeIf { it.isNotEmpty() }
    }
}

/**
 * A [T] DAO that runs every call on the active workspace's database. A query returning a `Flow`
 * restarts on the new database when the workspace changes, so screens follow a switch by themselves.
 */
internal inline fun <reified T : Any> WorkspaceDatabases.dao(noinline of: (SecuroDatabase) -> T): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java), WorkspaceDao(this, of)) as T

@PublishedApi
internal class WorkspaceDao<T : Any>(
    private val databases: WorkspaceDatabases,
    private val of: (SecuroDatabase) -> T,
) : InvocationHandler {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
        val arguments = args ?: emptyArray()
        return when {
            method.declaringClass == Any::class.java -> when (method.name) {
                "equals" -> proxy === arguments.firstOrNull()
                "hashCode" -> System.identityHashCode(proxy)
                else -> "WorkspaceDao(${method.declaringClass.simpleName})"
            }
            // Pinned to a workspace: its database, not following switches.
            method.returnType == Flow::class.java && PinnedWorkspace.current() != null -> call(of(databases.active()), method, arguments)
            method.returnType == Flow::class.java ->
                databases.current.flatMapLatest { database -> call(of(database), method, arguments) as Flow<*> }
            // Plain and suspending calls alike: a suspend function's continuation is its last argument.
            else -> call(of(databases.active()), method, arguments)
        }
    }

    private fun call(target: T, method: Method, arguments: Array<out Any?>): Any? = try {
        method.invoke(target, *arguments)
    } catch (exception: InvocationTargetException) {
        throw exception.targetException
    }
}
