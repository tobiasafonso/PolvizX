package com.example.stancetrees

import com.example.stancetrees.data.auth.GoogleAuthService
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

//------------------------------------------------------------------#
//                      IosGoogleSignInBridge                       #
//----Responsabilidad:----------------------------------------------#
//    - Actuar de puente entre Kotlin y Swift para presentar el     #
//      flujo nativo GIDSignIn sin romper IosGoogleSignInBridge.swift#
//------------------------------------------------------------------#

object IosGoogleSignInBridge {

    var onGoogleSignInRequested: (() -> Unit)? = null
    private var pendingCallback: ((String?) -> Unit)? = null

    internal fun requestSignIn(callback: (String?) -> Unit) {
        pendingCallback = callback
        val handler = onGoogleSignInRequested
        if (handler != null) {
            handler()
        } else {
            pendingCallback = null
            callback(null)
        }
    }

    fun completeWithToken(idToken: String) {
        pendingCallback?.invoke(idToken)
        pendingCallback = null
    }

    fun completeWithError() {
        pendingCallback?.invoke(null)
        pendingCallback = null
    }
}

//------------------------------------------------------------------#
//                      IosGoogleAuthService                        #
//----Responsabilidad:----------------------------------------------#
//    - Implementar GoogleAuthService suspendiendo hasta recibir el #
//      ID token desde Swift                                        #
//------------------------------------------------------------------#

class IosGoogleAuthService : GoogleAuthService {

    override suspend fun signIn(): String? {
        return suspendCoroutine { continuation ->
            IosGoogleSignInBridge.requestSignIn { idToken ->
                continuation.resume(idToken)
            }
        }
    }

    override suspend fun signOut() = Unit
}
