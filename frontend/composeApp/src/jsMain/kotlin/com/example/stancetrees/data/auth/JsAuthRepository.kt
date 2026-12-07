package com.example.stancetrees.data.auth

import kotlinx.coroutines.await
import kotlin.js.Promise

//------------------------------------------------------------------#
//                       JsFirebaseInterop                          #
//----Responsabilidad:----------------------------------------------#
//    - Encapsular los modulos JS de Firebase Web SDK               #
//------------------------------------------------------------------#

internal object JsFirebaseInterop {
    fun authModule(): dynamic = js("require('firebase/auth')")
    fun appModule(): dynamic = js("require('firebase/app')")
}

//------------------------------------------------------------------#
//                        JsAuthRepository                          #
//----Responsabilidad:----------------------------------------------#
//    - Implementar AuthRepository en Web JS delegando sobre        #
//      el SDK oficial de Firebase Auth                             #
//------------------------------------------------------------------#

class JsAuthRepository : AuthRepository {

    private var activeUser: AuthUser? = null
    override val currentUser: AuthUser? get() = activeUser

    private suspend inline fun runEmailAction(crossinline call: (dynamic, dynamic) -> dynamic): AuthResult {
        return try {
            val authModule = JsFirebaseInterop.authModule()
            val auth = authModule.getAuth()
            val result = call(authModule, auth).unsafeCast<Promise<dynamic>>().await()
            activeUser = AuthUser(result.user.uid as String, result.user.email as? String)
            AuthResult.Success
        } catch (e: Exception) {
            AuthResult.Error(AuthErrorMapper.toFriendlyMessage(e.message))
        }
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult {
        return runEmailAction { module, auth -> module.signInWithEmailAndPassword(auth, email, password) }
    }

    override suspend fun registerWithEmail(email: String, password: String): AuthResult {
        return runEmailAction { module, auth -> module.createUserWithEmailAndPassword(auth, email, password) }
    }

    override suspend fun sendPasswordReset(email: String): AuthResult {
        return try {
            val authModule = JsFirebaseInterop.authModule()
            val auth = authModule.getAuth()
            authModule.sendPasswordResetEmail(auth, email).unsafeCast<Promise<dynamic>>().await()
            AuthResult.Success
        } catch (e: Exception) {
            AuthResult.Error(AuthErrorMapper.toFriendlyMessage(e.message))
        }
    }

    override suspend fun signInWithGoogleToken(idToken: String, accessToken: String?): AuthResult {
        val auth = JsFirebaseInterop.authModule().getAuth()
        val user: dynamic = auth.currentUser
        return if (user != null) {
            activeUser = AuthUser(user.uid as String, user.email as? String)
            AuthResult.Success
        } else {
            AuthResult.Error("No user signed in after Google login.")
        }
    }

    override suspend fun signOut() {
        val authModule = JsFirebaseInterop.authModule()
        val auth = authModule.getAuth()
        authModule.signOut(auth).unsafeCast<Promise<dynamic>>().await()
        activeUser = null
    }
}
