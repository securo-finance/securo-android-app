package com.usesecuro.feature.agents.repositoryapi

/** One change the agent made to its memory (Securo's `MemoryChange`). */
data class MemoryChange(
    val op: MemoryOp,
    val id: String,
    /** What the entry says now; for a removal, the server leaves it out. */
    val content: String? = null,
    /** What it said before an update or a removal. */
    val previous: String? = null,
    /** Shared with everyone in the workspace, rather than kept about this person. */
    val forEveryone: Boolean = false,
    /** Kept for this agent only, not all of the workspace's agents. */
    val agentOnly: Boolean = false,
) {
    /** The text the receipt shows: what was remembered, or what was forgotten. */
    val shown: String get() = (if (op == MemoryOp.REMOVE) previous else content).orEmpty()

    companion object {
        const val SCOPE_GENERAL = "general"
        const val SCOPE_PERSON = "person"
    }
}

enum class MemoryOp {
    ADD,
    UPDATE,
    REMOVE,
    ;

    companion object {
        fun fromWire(value: String?): MemoryOp? = entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}

/** How undoing a memory receipt went. */
sealed interface MemoryUndo {
    /** Back to how it was. [changedSince] when an entry was edited after the agent's change and kept as edited. */
    data class Undone(val changedSince: Boolean = false) : MemoryUndo

    data class Failed(val error: AgentsError) : MemoryUndo
}
