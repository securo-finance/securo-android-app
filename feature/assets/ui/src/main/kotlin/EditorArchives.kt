package com.usesecuro.feature.assets.ui

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The holdings archived in this app's editor and not yet announced. The list offers "Moved to
 * Archived · Undo" only for these: a holding archived elsewhere (the web, another device, another
 * member) and brought in by a sync wasn't the person's own act here, and a viewer can't undo it.
 */
@Singleton
internal class EditorArchives @Inject constructor() {
    private val ids: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** The editor is archiving [id]. */
    fun mark(id: String) {
        ids += id
    }

    /** Whether [id] was archived in the editor; it is announced once. */
    fun claim(id: String): Boolean = ids.remove(id)
}
