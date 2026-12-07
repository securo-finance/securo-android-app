package com.usesecuro.feature.agents.ui.chat.attach

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface ChatFilesModule {
    @Binds
    fun bindsChatFiles(files: AndroidChatFiles): ChatFiles
}
