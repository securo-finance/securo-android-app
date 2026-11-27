package com.usesecuro.core.session.di

import com.usesecuro.core.common.unit.MILLIS_PER_SECOND
import com.usesecuro.core.session.EpochSecondsClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** The session's clock: the phone's. (Debug builds can move it forward to test an expired session.) */
@Module
@InstallIn(SingletonComponent::class)
internal object SessionClockModule {
    @Provides
    fun providesEpochSecondsClock(): EpochSecondsClock =
        EpochSecondsClock { System.currentTimeMillis() / MILLIS_PER_SECOND }
}
