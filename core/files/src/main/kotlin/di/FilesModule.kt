package com.usesecuro.core.files.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.common.network.di.ApplicationScope
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.files.AndroidDocumentRenderer
import com.usesecuro.core.files.ContentResolverDocumentFiles
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.DocumentRenderer
import com.usesecuro.core.files.EncryptedFileStore
import com.usesecuro.core.files.KeystoreStreamingAeadSource
import com.usesecuro.core.files.PrivateFiles
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

@Module
@InstallIn(SingletonComponent::class)
internal interface FilesModule {
    @Binds
    fun bindsDocumentFiles(files: ContentResolverDocumentFiles): DocumentFiles

    companion object {
        @Provides
        @Singleton
        fun providesPrivateFiles(
            @ApplicationContext context: Context,
            @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
            @ApplicationScope scope: CoroutineScope,
        ): PrivateFiles = PrivateFiles(
            // noBackupFilesDir: never in backups or device transfers (STORAGE-2). Lazily: it creates
            // the folder, disk work Hilt would otherwise do on the main thread.
            root = { File(context.noBackupFilesDir, "files") },
            ioDispatcher = ioDispatcher,
            scope = scope,
        )

        @Provides
        fun providesDocumentRenderer(
            files: PrivateFiles,
            @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
            @Dispatcher(Default) defaultDispatcher: CoroutineDispatcher,
        ): DocumentRenderer = AndroidDocumentRenderer(files, ioDispatcher, defaultDispatcher)

        /** Scratch files can hold the user's documents: they go on sign-out. */
        @Provides
        @IntoSet
        fun providesPrivateFilesCleaner(files: PrivateFiles): SessionDataCleaner = SessionDataCleaner { files.clear() }

        @Provides
        @Singleton
        fun providesEncryptedFileStore(
            @ApplicationContext context: Context,
            @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
        ): EncryptedFileStore = EncryptedFileStore(
            // noBackupFilesDir, resolved lazily like PrivateFiles'; the key loads on first use, off main.
            root = { File(context.noBackupFilesDir, "files/outbox") },
            keys = KeystoreStreamingAeadSource(context),
            ioDispatcher = ioDispatcher,
        )

        /** Kept files (attachments waiting to upload) are the user's: they go on sign-out and "Clear cached data". */
        @Provides
        @IntoSet
        fun providesEncryptedFilesCleaner(store: EncryptedFileStore): SessionDataCleaner = SessionDataCleaner { store.clear() }
    }
}
