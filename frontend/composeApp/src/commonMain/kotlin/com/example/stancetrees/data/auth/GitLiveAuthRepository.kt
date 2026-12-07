package com.example.stancetrees.data.auth

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.GoogleAuthProvider
import dev.gitlive.firebase.auth.auth

//------------------------------------------------------------------#
//                      GitLiveAuthRepository                       #
//----Responsabilidad:----------------------------------------------#
//    - Implementar AuthRepository de forma compartida para Android #
//      e iOS usando GitLive Firebase sin duplicar codigo           #
//------------------------------------------------------------------#

class GitLiveAuthRepository : AuthRepository {

    override val currentUser: AuthUser?
        get() = Firebase.auth.currentUser?.let { AuthUser(it.uid, it.email) }

    private suspend inline fun runAuthAction(block: suspend () -> Unit): AuthResult {
        return try {
            block()
            AuthResult.Success
        } catch (e: Exception) {
            AuthResult.Error(AuthErrorMapper.toFriendlyMessage(e.message))
        }
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult {
        return runAuthAction { Firebase.auth.signInWithEmailAndPassword(email, password) }
    }

    override suspend fun registerWithEmail(email: String, password: String): AuthResult {
        return runAuthAction { Firebase.auth.createUserWithEmailAndPassword(email, password) }
    }

    override suspend fun sendPasswordReset(email: String): AuthResult {
        return runAuthAction { Firebase.auth.sendPasswordResetEmail(email) }
    }

    override suspend fun signInWithGoogleToken(idToken: String, accessToken: String?): AuthResult {
        return runAuthAction {
            val credential = GoogleAuthProvider.credential(idToken, accessToken)
            Firebase.auth.signInWithCredential(credential)
        }
    }

    override suspend fun signOut() {
        Firebase.auth.signOut()
    }
}
