package com.usesecuro.feature.auth.ui.sso

import com.usesecuro.feature.auth.repositoryapi.SingleSignOnReturn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SingleSignOnReturnsTest {

    @Test
    fun readsTheReturnAddress() {
        val code = singleSignOnReturn(code = "one-time", error = null, description = null)

        assertEquals("one-time", (code as SingleSignOnReturn.Code).value)
        assertEquals(SingleSignOnReturn.Canceled, singleSignOnReturn(null, "access_denied", null))
        assertEquals(SingleSignOnReturn.Refused, singleSignOnReturn(null, "access_denied", "Email not verified"))
        assertEquals(SingleSignOnReturn.Failed, singleSignOnReturn(null, "server_error", null))
        // An error wins over a code beside it.
        assertEquals(SingleSignOnReturn.Failed, singleSignOnReturn("one-time", "server_error", null))
        assertNull(singleSignOnReturn(null, null, null))
        assertNull(singleSignOnReturn("", "", "text"))
    }

    @Test
    fun usingAReturnLeavesANewerOne() {
        val returns = SingleSignOnReturns()
        val newer = SingleSignOnReturn.Code("newer")
        returns.offer(SingleSignOnReturn.Canceled)
        returns.offer(newer)

        returns.consume(SingleSignOnReturn.Canceled)
        assertSame(newer, returns.pending.value)

        returns.consume(newer)
        assertNull(returns.pending.value)
    }
}
