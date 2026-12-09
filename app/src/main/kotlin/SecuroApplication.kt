package com.usesecuro.securoapp

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import com.usesecuro.core.common.network.di.ApplicationScope
import com.usesecuro.core.files.EncryptedFileStore
import com.usesecuro.core.files.PrivateFiles
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class SecuroApplication : Application(), Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var privateFiles: Lazy<PrivateFiles>

    @Inject
    lateinit var encryptedFiles: Lazy<EncryptedFileStore>

    @Inject
    @ApplicationScope
    lateinit var applicationScope: Lazy<CoroutineScope>

    override fun onCreate() {
        super.onCreate()
        enableStrictModeWhenDebuggable()
        initEmojiSet()
        // Scratch files a crash or a kill left behind (previews, half-done copies).
        privateFiles.get().sweepInBackground()
        // Attachments picked for a form that was never saved (the process died with it open).
        applicationScope.get().launch { encryptedFiles.get().sweep() }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
