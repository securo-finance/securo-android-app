package com.usesecuro.core.charts.common.data

/**
 * Typed values carried with a chart model, such as x-axis labels, so formatters stay constant
 * objects instead of lambdas that capture (and change with) screen data. Mirrors Vico's `ExtraStore`.
 */
abstract class ExtraStore internal constructor() {
    /** Keys compare by identity: declare each one once, e.g. in a companion object. */
    class Key<T : Any>

    internal abstract val entries: Map<Key<*>, Any>

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> getOrNull(key: Key<T>): T? = entries[key] as T?

    operator fun <T : Any> get(key: Key<T>): T = checkNotNull(getOrNull(key)) { "No value stored for this key" }

    operator fun contains(key: Key<*>): Boolean = key in entries

    override fun equals(other: Any?): Boolean = this === other || other is ExtraStore && entries == other.entries

    override fun hashCode(): Int = entries.hashCode()

    companion object {
        val Empty: ExtraStore = MutableExtraStore()
    }
}

class MutableExtraStore : ExtraStore() {
    override val entries = mutableMapOf<Key<*>, Any>()

    operator fun <T : Any> set(key: Key<T>, value: T) {
        entries[key] = value
    }

    fun remove(key: Key<*>) {
        entries.remove(key)
    }

    fun clear() = entries.clear()

    internal fun snapshot(): ExtraStore = MutableExtraStore().also { it.entries.putAll(entries) }
}
