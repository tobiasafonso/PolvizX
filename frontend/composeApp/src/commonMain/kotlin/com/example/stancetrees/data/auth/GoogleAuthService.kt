package com.example.stancetrees.data.auth

//------------------------------------------------------------------#
//                        GoogleAuthService                         #
//----Responsabilidad:----------------------------------------------#
//    - Abstraer el flujo nativo/OAuth de Google Sign-In por target #
//------------------------------------------------------------------#

interface GoogleAuthService {
    suspend fun signIn(): String?
    suspend fun signOut()
}
