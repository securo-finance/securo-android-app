package com.usesecuro.feature.groups.ui.settle

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** Tells an open group's detail that a settlement was recorded on the "Settle up" screen, so it reads its balances again. */
@Singleton
internal class GroupEvents @Inject constructor() {
    private val _settled = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** The group's id. */
    val settled: SharedFlow<String> = _settled

    fun notifySettled(groupId: String) {
        _settled.tryEmit(groupId)
    }
}
