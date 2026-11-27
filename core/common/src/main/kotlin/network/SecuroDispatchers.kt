package com.usesecuro.core.common.network

import javax.inject.Qualifier
import kotlin.annotation.AnnotationRetention.RUNTIME

@Qualifier
@Retention(RUNTIME)
annotation class Dispatcher(val securoDispatcher: SecuroDispatchers)

enum class SecuroDispatchers {
    Default,
    IO,
}
