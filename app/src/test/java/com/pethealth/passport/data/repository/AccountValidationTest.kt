package com.pethealth.passport.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountValidationTest {

    @Test
    fun emailValidation() {
        assertTrue(AccountValidation.isValidEmail("owner@example.com"))
        assertTrue(AccountValidation.isValidEmail("  a.b+c@sub.domain.vn "))
        assertFalse(AccountValidation.isValidEmail("not-an-email"))
        assertFalse(AccountValidation.isValidEmail("a@b"))
        assertFalse(AccountValidation.isValidEmail(""))
    }

    @Test
    fun passwordValidation() {
        assertTrue(AccountValidation.isValidPassword("secret1"))
        assertFalse(AccountValidation.isValidPassword("12345"))
        assertFalse(AccountValidation.isValidPassword(""))
    }

    @Test
    fun displayNameFallsBackSafely() {
        assertEquals("Owner", AccountValidation.displayNameOrDefault("  ", "Owner"))
        assertEquals("Người dùng", AccountValidation.displayNameOrDefault("", ""))
        assertEquals("Minh", AccountValidation.displayNameOrDefault("  Minh  ", "Owner"))
    }

    @Test
    fun localDataCanOnlyBeClaimedBySameAccount() {
        assertTrue(AccountValidation.canClaimLocalData(null, "uid-a"))
        assertTrue(AccountValidation.canClaimLocalData("uid-a", "uid-a"))
        assertFalse(AccountValidation.canClaimLocalData("uid-a", "uid-b"))
    }
}
