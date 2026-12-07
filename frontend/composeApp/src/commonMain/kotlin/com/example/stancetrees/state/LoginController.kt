package com.example.stancetrees.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.stancetrees.data.auth.AuthRepository
import com.example.stancetrees.data.auth.AuthResult
import com.example.stancetrees.data.auth.GoogleAuthService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

//------------------------------------------------------------------#
//                         LoginController                          #
//----Responsabilidad:----------------------------------------------#
//    - Gestionar el estado de formulario, validacion de campos y   #
//      flujos de autenticacion por email y Google                  #
//------------------------------------------------------------------#

enum class LoginMode { SIGN_IN, REGISTER, FORGOT_PASSWORD }

class LoginScreenState {
    var mode by mutableStateOf(LoginMode.SIGN_IN)
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var confirmPassword by mutableStateOf("")
    var showPassword by mutableStateOf(false)
    var isLoading by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var infoMessage by mutableStateOf<String?>(null)

    fun clearMessages() {
        errorMessage = null
        infoMessage = null
    }

    fun isEmailValid(): Boolean = email.contains("@") && email.contains(".")
    fun isPasswordValid(): Boolean = password.length >= 6
    fun passwordsMatch(): Boolean = password == confirmPassword
}

class LoginController(
    private val state: LoginScreenState,
    private val authRepository: AuthRepository,
    private val googleAuthService: GoogleAuthService,
    private val scope: CoroutineScope,
    private val onLoginSuccess: () -> Unit
) {
    fun switchMode(newMode: LoginMode) {
        state.mode = newMode
        state.clearMessages()
    }

    fun submitPrimaryAction() {
        val validationError = validateCurrentForm()
        if (validationError != null) {
            state.clearMessages()
            state.errorMessage = validationError
            return
        }

        launchAuthTask {
            val trimmedEmail = state.email.trim()
            when (state.mode) {
                LoginMode.SIGN_IN -> handleAuthResult(authRepository.signInWithEmail(trimmedEmail, state.password))
                LoginMode.REGISTER -> handleAuthResult(authRepository.registerWithEmail(trimmedEmail, state.password))
                LoginMode.FORGOT_PASSWORD -> handleResetResult(authRepository.sendPasswordReset(trimmedEmail))
            }
        }
    }

    fun submitGoogleSignIn() {
        launchAuthTask {
            val token = googleAuthService.signIn()
            if (token != null) {
                handleAuthResult(authRepository.signInWithGoogleToken(token))
            } else {
                state.errorMessage = "Google sign-in was cancelled."
            }
        }
    }

    private fun validateCurrentForm(): String? {
        if (!state.isEmailValid()) return "Enter a valid email."
        if (state.mode == LoginMode.FORGOT_PASSWORD) return null
        if (!state.isPasswordValid()) return "Password must be at least 6 characters."
        if (state.mode == LoginMode.REGISTER && !state.passwordsMatch()) return "Passwords do not match."
        return null
    }

    private fun launchAuthTask(block: suspend () -> Unit) {
        scope.launch {
            state.clearMessages()
            state.isLoading = true
            try {
                block()
            } catch (e: Exception) {
                state.errorMessage = e.message ?: "Unexpected authentication error."
            } finally {
                state.isLoading = false
            }
        }
    }

    private fun handleAuthResult(result: AuthResult) {
        when (result) {
            is AuthResult.Success -> onLoginSuccess()
            is AuthResult.Error -> state.errorMessage = result.message
        }
    }

    private fun handleResetResult(result: AuthResult) {
        when (result) {
            is AuthResult.Success -> {
                state.infoMessage = "Recovery email sent. Check your inbox."
                state.mode = LoginMode.SIGN_IN
            }
            is AuthResult.Error -> state.errorMessage = result.message
        }
    }
}
