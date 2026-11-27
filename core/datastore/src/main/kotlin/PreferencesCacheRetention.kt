package com.usesecuro.core.datastore

import kotlinx.coroutines.flow.first
import com.usesecuro.core.common.cache.CacheRetention
import com.usesecuro.core.model.KEEP_FOREVER
import javax.inject.Inject

/** Preferences › "Keep data on this device", read once per sync pass. */
internal class PreferencesCacheRetention @Inject constructor(
    private val preferences: UserPreferencesDataSource,
) : CacheRetention {
    override suspend fun keepMonths(): Int? =
        preferences.preferences.first().cacheRetentionMonths.takeIf { it != KEEP_FOREVER }
}
