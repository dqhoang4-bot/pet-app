package com.pethealth.passport.data.repository

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthFoundationTest {

    @Test
    fun firebaseAuthRepository_withoutConfig_failsGracefully() = runBlocking {
        val repository = FirebaseAuthRepository(null)
        assertFalse(repository.isConfigured)
        assertNull(repository.observeAuthState().first())

        val register = repository.register("a@b.com", "secret123", "A")
        assertTrue(register is AuthResult.Error)

        val login = repository.login("a@b.com", "secret123")
        assertTrue(login is AuthResult.Error)

        val reset = repository.resetPassword("a@b.com")
        assertTrue(reset is AuthResult.Error)

        // Logout must not crash when Firebase is not configured.
        repository.logout()
    }
}
