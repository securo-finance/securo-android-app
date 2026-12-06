package com.usesecuro.feature.groups.ui.navigation

import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.feature.groups.ui.search.GroupSearchRoute
import com.usesecuro.feature.groups.navigation.GroupSearchKey
import com.usesecuro.feature.groups.ui.settle.SettleUpRoute
import com.usesecuro.feature.groups.navigation.SettleUpKey
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.groups.navigation.GroupDetailKey
import com.usesecuro.feature.groups.navigation.GroupEditorKey
import com.usesecuro.feature.groups.navigation.GroupsKey
import com.usesecuro.feature.groups.ui.GroupsRoute
import com.usesecuro.feature.groups.ui.detail.GroupDetailRoute
import com.usesecuro.feature.groups.ui.editor.GroupEditorRoute

/**
 * Registers the split group screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.groupsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<GroupsKey> {
        GroupsRoute(onNavigate = navigate, onBack = back)
    }
    entry<GroupSearchKey> {
        GroupSearchRoute(onOpenGroup = { navigate(GroupDetailKey(it)) }, onBack = back)
    }
    // A group's detail grows out of its row; from anywhere else it slides in.
    entry<GroupDetailKey>(
        metadata = { key -> ContainerTransform.target(ContainerTransform.group(key.groupId)) },
    ) { key ->
        GroupDetailRoute(
            groupId = key.groupId,
            onEdit = { navigate(GroupEditorKey(key.groupId)) },
            onSettleUp = { start ->
                navigate(
                    SettleUpKey(
                        key.groupId,
                        start.fromMemberId,
                        start.toMemberId,
                        start.amount?.toPlainString(),
                        start.currency
                    )
                )
            },
            onBack = back,
        )
    }
    entry<SettleUpKey> { key ->
        SettleUpRoute(key = key, onDone = back, onBack = back)
    }
    entry<GroupEditorKey> { key ->
        GroupEditorRoute(groupId = key.groupId, onDone = back, onDeleted = back, onBack = back)
    }
}
