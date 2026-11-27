package com.usesecuro.core.security.di

import android.content.Context
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.security.vault.CredentialVault
import com.usesecuro.core.security.vault.KeystoreVaultKeyProvider
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.security.vault.VaultKeyProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher

@Module
@InstallIn(SingletonComponent::class)
internal interface SecurityModule {
    @Binds
    fun bindsVaultKeyProvider(provider: KeystoreVaultKeyProvider): VaultKeyProvider

    companion object {
        @Provides
        @Singleton
        fun providesTokenVault(
            @ApplicationContext context: Context,
            keyProvider: VaultKeyProvider,
            @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
        ): TokenVault = TokenVault(
            keyProvider = keyProvider,
            // noBackupFilesDir: never in backups or device transfers (STORAGE-2).
            // Lazily: noBackupFilesDir creates the folder, disk work Hilt would do on the main thread.
            fileProvider = { File(context.noBackupFilesDir, "vault/session.bin") },
            ioDispatcher = ioDispatcher,
        )

        @Provides
        @Singleton
        fun providesCredentialVault(
            @ApplicationContext context: Context,
            keyProvider: VaultKeyProvider,
            @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
        ): CredentialVault = CredentialVault(
            keyProvider = keyProvider,
            fileProvider = { File(context.noBackupFilesDir, "vault/credentials.bin") },
            ioDispatcher = ioDispatcher,
        )
    }
}
