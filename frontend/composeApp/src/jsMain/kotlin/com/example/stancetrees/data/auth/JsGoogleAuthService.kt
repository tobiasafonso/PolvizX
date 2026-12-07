package com.example.stancetrees.data.auth

import kotlinx.coroutines.await
import kotlin.js.Promise

//------------------------------------------------------------------#
//                       JsGoogleAuthService                        #
//----Responsabilidad:----------------------------------------------#
//    - Autenticar con Google en navegador usando signInWithPopup   #
//------------------------------------------------------------------#

class JsGoogleAuthService : GoogleAuthService {

    override suspend fun signIn(): String? {
        val authModule = JsFirebaseInterop.authModule()
        val auth = authModule.getAuth()
        val provider = js("new (require('firebase/auth')).GoogleAuthProvider()")
        val result = authModule.signInWithPopup(auth, provider).unsafeCast<Promise<dynamic>>().await()
        return result.user.uid as? String
    }

    override suspend fun signOut() = Unit
}
