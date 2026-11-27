package com.usesecuro.feature.assets.ui.di

import android.content.Context
import coil3.SingletonImageLoader
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.common.session.SessionDataCleaner

/**
 * Coil keeps ticker logos in its memory and disk caches; those images hint at the signed-out user's
 * holdings to whoever uses the device next. Clear both on sign-out (SECURITY_PENDING item C). The
 * disk clear is blocking, so it runs off the main thread.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AssetsImageCacheModule {
    @Provides
    @IntoSet
    fun providesImageCacheCleaner(
        @ApplicationContext context: Context,
        @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
    ): SessionDataCleaner = SessionDataCleaner {
        val imageLoader = SingletonImageLoader.get(context)
        imageLoader.memoryCache?.clear()
        withContext(ioDispatcher) { imageLoader.diskCache?.clear() }
    }
}
