package com.example.stancetrees.data.auth

//------------------------------------------------------------------#
//                         AuthRepository                           #
//----Responsabilidad:----------------------------------------------#
//    - Definir la abstraccion de autenticacion independiente de la #
//      plataforma (Android, iOS, Desktop JVM, Web JS)              #
//------------------------------------------------------------------#

data class AuthUser(val uid: String, val email: String?)

sealed class AuthResult {
    object Success : AuthResult()
    data class Error(val message: String) : AuthResult()
}

interface AuthRepository {
    val currentUser: AuthUser?

    suspend fun signInWithEmail(email: String, password: String): AuthResult
    suspend fun registerWithEmail(email: String, password: String): AuthResult
    suspend fun sendPasswordReset(email: String): AuthResult
    suspend fun signInWithGoogleToken(idToken: String, accessToken: String? = null): AuthResult
    suspend fun signOut()
}
