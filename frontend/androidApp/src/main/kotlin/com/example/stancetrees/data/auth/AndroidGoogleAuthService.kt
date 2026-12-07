package com.example.stancetrees.data.auth

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

//------------------------------------------------------------------#
//                    AndroidGoogleAuthService                      #
//----Responsabilidad:----------------------------------------------#
//    - Obtener el Google ID Token en Android mediante Credential   #
//      Manager para autenticar luego en Firebase Auth              #
//------------------------------------------------------------------#

private const val GOOGLE_WEB_CLIENT_ID =
    "500582503704-elp2qnnm29d21bcq7vu4glu8v3vir824.apps.googleusercontent.com"

class AndroidGoogleAuthService(private val activity: Activity) : GoogleAuthService {

    override suspend fun signIn(): String? {
        val credentialManager = CredentialManager.create(activity)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(GOOGLE_WEB_CLIENT_ID)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val credential = credentialManager.getCredential(activity, request).credential
        val isGoogleToken = credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL

        return if (isGoogleToken) {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } else {
            null
        }
    }

    override suspend fun signOut() = Unit
}
