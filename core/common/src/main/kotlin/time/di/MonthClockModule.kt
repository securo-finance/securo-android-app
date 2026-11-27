package com.usesecuro.core.common.time.di

import com.usesecuro.core.common.time.DayClock
import com.usesecuro.core.common.time.MonthClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.datetime.toKotlinLocalDate

@Module
@InstallIn(SingletonComponent::class)
object MonthClockModule {
    @Provides
    fun providesMonthClock(): MonthClock = MonthClock { java.time.LocalDate.now().withDayOfMonth(1).toKotlinLocalDate() }

    @Provides
    fun providesDayClock(): DayClock = DayClock { java.time.LocalDate.now().toKotlinLocalDate() }
}
