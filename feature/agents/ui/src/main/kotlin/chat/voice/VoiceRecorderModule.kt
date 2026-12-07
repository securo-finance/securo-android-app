package com.usesecuro.feature.agents.ui.chat.voice

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface VoiceRecorderModule {
    @Binds
    fun bindsVoiceRecorder(recorder: AndroidVoiceRecorder): VoiceRecorder
}
