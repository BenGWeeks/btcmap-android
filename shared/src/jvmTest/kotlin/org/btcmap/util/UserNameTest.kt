package org.btcmap.util

import org.junit.Assert
import org.junit.Test

class UserNameTest {

    @Test
    fun preferredUserName_usesDisplayNameWhenSet() {
        Assert.assertEquals("Satoshi", preferredUserName("satoshi", "Satoshi"))
    }

    @Test
    fun preferredUserName_fallsBackToUsernameWhenDisplayNameMissingOrBlank() {
        Assert.assertEquals("satoshi", preferredUserName("satoshi", null))
        Assert.assertEquals("satoshi", preferredUserName("satoshi", ""))
        Assert.assertEquals("satoshi", preferredUserName("satoshi", "   "))
    }
}
