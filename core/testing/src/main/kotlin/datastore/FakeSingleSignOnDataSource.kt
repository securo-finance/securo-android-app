package com.usesecuro.core.testing.datastore

import com.usesecuro.core.datastore.SingleSignOnAttempt
import com.usesecuro.core.datastore.SingleSignOnDataSource

class FakeSingleSignOnDataSource : SingleSignOnDataSource {
    var attempt: SingleSignOnAttempt? = null
        private set

    override suspend fun start(attempt: SingleSignOnAttempt) {
        this.attempt = attempt
    }

    override suspend fun take(): SingleSignOnAttempt? = attempt.also { attempt = null }
}
