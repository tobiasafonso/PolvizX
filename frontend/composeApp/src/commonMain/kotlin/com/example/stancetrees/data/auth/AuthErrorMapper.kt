package com.example.stancetrees.data.auth

//------------------------------------------------------------------#
//                         AuthErrorMapper                          #
//----Responsabilidad:----------------------------------------------#
//    - Traducir codigos tecnicos de Firebase Auth a mensajes claros#
//    - Centralizar el mapeo para evitar duplicacion por plataforma #
//------------------------------------------------------------------#

object AuthErrorMapper {

    private val errorRules: List<Pair<List<String>, String>> = listOf(
        listOf("EMAIL_NOT_FOUND", "user-not-found", "no user record") to "No account found with that email.",
        listOf("INVALID_PASSWORD", "wrong-password", "password is invalid") to "Incorrect password.",
        listOf("INVALID_EMAIL", "invalid-email", "badly formatted") to "Invalid email address.",
        listOf("EMAIL_EXISTS", "email-already-in-use") to "An account already exists with that email.",
        listOf("WEAK_PASSWORD", "weak-password") to "Password must be at least 6 characters.",
        listOf("TOO_MANY_ATTEMPTS", "too-many-requests") to "Too many attempts. Try again later.",
        listOf("USER_DISABLED", "user-disabled") to "This account has been disabled.",
        listOf("INVALID_LOGIN_CREDENTIALS", "invalid-credential", "invalid-login-credentials") to
            "Incorrect email or password."
    )

    // Recibe el mensaje crudo de Firebase y devuelve un texto legible para UI
    fun toFriendlyMessage(rawMessage: String?): String {
        if (rawMessage.isNullOrBlank()) return "Unknown authentication error."
        val matched = errorRules.firstOrNull { (tokens, _) ->
            tokens.any { token -> rawMessage.contains(token, ignoreCase = true) }
        }
        return matched?.second ?: rawMessage
    }
}
