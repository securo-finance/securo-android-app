package com.usesecuro.core.datastore.di

import com.usesecuro.core.datastore.WorkspacesCacheDataSource
import com.usesecuro.core.datastore.EncryptedWorkspacesCacheDataSource
import com.usesecuro.core.datastore.StoredWorkspaces
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.common.network.di.ApplicationScope
import com.usesecuro.core.datastore.EncryptedJsonSerializer
import com.usesecuro.core.datastore.EncryptedServerConfigDataSource
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.datastore.EncryptedSingleSignOnDataSource
import com.usesecuro.core.datastore.SingleSignOnDataSource
import com.usesecuro.core.datastore.StoredSingleSignOn
import com.usesecuro.core.datastore.StoredUserPreferences
import com.usesecuro.core.datastore.EncryptedUserPreferencesDataSource
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.datastore.PreferencesCacheRetention
import com.usesecuro.core.common.cache.CacheRetention
import com.usesecuro.core.datastore.ServerConfigPreferences
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal interface DataStoreBindsModule {
    @Binds
    fun bindsServerConfigDataSource(dataSource: EncryptedServerConfigDataSource): ServerConfigDataSource

    @Binds
    fun bindsUserPreferencesDataSource(dataSource: EncryptedUserPreferencesDataSource): UserPreferencesDataSource

    @Binds
    fun bindsCacheRetention(retention: PreferencesCacheRetention): CacheRetention

    @Binds
    fun bindsWorkspacesCacheDataSource(dataSource: EncryptedWorkspacesCacheDataSource): WorkspacesCacheDataSource

    @Binds
    fun bindsSingleSignOnDataSource(dataSource: EncryptedSingleSignOnDataSource): SingleSignOnDataSource
}

@Module
@InstallIn(SingletonComponent::class)
internal object DataStoreModule {

    private const val SERVER_CONFIG_FILE = "server_config.enc"
    private const val USER_PREFERENCES_FILE = "user_preferences.enc"
    private const val WORKSPACES_FILE = "workspaces.enc"
    private const val SINGLE_SIGN_ON_FILE = "single_sign_on.enc"

    @Provides
    @Singleton
    fun providesSingleSignOnDataStore(
        @ApplicationContext context: Context,
        @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<StoredSingleSignOn> = DataStoreFactory.create(
        serializer = EncryptedJsonSerializer(
            aead = dataStoreAead(context)::value,
            serializer = StoredSingleSignOn.serializer(),
            associatedData = SINGLE_SIGN_ON_FILE.encodeToByteArray(),
            defaultValue = StoredSingleSignOn(),
        ),
        scope = CoroutineScope(scope.coroutineContext + ioDispatcher),
    ) {
        File(context.noBackupFilesDir, "datastore/$SINGLE_SIGN_ON_FILE")
    }

    @Provides
    @Singleton
    fun providesWorkspacesDataStore(
        @ApplicationContext context: Context,
        @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<StoredWorkspaces> = DataStoreFactory.create(
        serializer = EncryptedJsonSerializer(
            aead = dataStoreAead(context)::value,
            serializer = StoredWorkspaces.serializer(),
            associatedData = WORKSPACES_FILE.encodeToByteArray(),
            defaultValue = StoredWorkspaces(),
        ),
        scope = CoroutineScope(scope.coroutineContext + ioDispatcher),
    ) {
        File(context.noBackupFilesDir, "datastore/$WORKSPACES_FILE")
    }

    @Provides
    @Singleton
    fun providesUserPreferencesDataStore(
        @ApplicationContext context: Context,
        @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<StoredUserPreferences> = DataStoreFactory.create(
        serializer = EncryptedJsonSerializer(
            aead = dataStoreAead(context)::value,
            serializer = StoredUserPreferences.serializer(),
            associatedData = USER_PREFERENCES_FILE.encodeToByteArray(),
            defaultValue = StoredUserPreferences(),
        ),
        scope = CoroutineScope(scope.coroutineContext + ioDispatcher),
    ) {
        File(context.noBackupFilesDir, "datastore/$USER_PREFERENCES_FILE")
    }

    @Provides
    @Singleton
    fun providesServerConfigDataStore(
        @ApplicationContext context: Context,
        @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<ServerConfigPreferences> = DataStoreFactory.create(
        serializer = EncryptedJsonSerializer(
            aead = dataStoreAead(context)::value,
            serializer = ServerConfigPreferences.serializer(),
            associatedData = SERVER_CONFIG_FILE.encodeToByteArray(),
            defaultValue = ServerConfigPreferences(),
        ),
        scope = CoroutineScope(scope.coroutineContext + ioDispatcher),
    ) {
        // noBackupFilesDir: never included in backups or device transfers (STORAGE-2).
        File(context.noBackupFilesDir, "datastore/$SERVER_CONFIG_FILE")
    }

    /**
     * AES-256-GCM key for DataStore files. The keyset is wrapped by a non-exportable Android
     * Keystore key, so a copy of the app's files is useless off the device (spec section 8).
     * Built lazily, on DataStore's IO thread, because Keystore access is slow.
     */
    /** One Keystore-wrapped keyset for every DataStore file; created on first use. */
    @Volatile
    private var aead: Lazy<Aead>? = null

    private fun dataStoreAead(context: Context): Lazy<Aead> =
        aead ?: synchronized(this) { aead ?: createAead(context).also { aead = it } }

    private fun createAead(context: Context): Lazy<Aead> = lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, "securo_datastore_keyset", "securo_datastore_keyset_prefs")
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri("android-keystore://securo_datastore_master_key")
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }
}
