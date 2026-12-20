package com.restroomfinder.app

import org.junit.Assert.assertEquals
import org.junit.Test

class Phase0SetupTest {
    @Test
    fun applicationPackageMatchesExpected() {
        assertEquals("com.restroomfind.app", BuildConfig.APPLICATION_ID)
    }
}
