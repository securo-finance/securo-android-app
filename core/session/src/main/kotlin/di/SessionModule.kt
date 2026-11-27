package com.usesecuro.core.session.di

import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.session.SessionDataOwner
import com.usesecuro.core.session.SharedPreferencesSessionDataOwner
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

@Module
@InstallIn(SingletonComponent::class)
internal interface SessionModule {
    @Binds
    fun bindsSessionTokenProvider(sessionManager: SessionManager): SessionTokenProvider

    @Binds
    fun bindsSessionDataOwner(owner: SharedPreferencesSessionDataOwner): SessionDataOwner

    /** Features and `:app-database` contribute cleaners with `@IntoSet`; the set may be empty. */
    @Multibinds
    fun sessionDataCleaners(): Set<SessionDataCleaner>

    // The clock (EpochSecondsClock) comes from SessionClockModule: debug builds can move it forward.
}
