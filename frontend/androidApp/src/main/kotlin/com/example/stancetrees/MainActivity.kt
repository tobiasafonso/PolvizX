package com.example.stancetrees

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.stancetrees.data.auth.AndroidGoogleAuthService
import com.example.stancetrees.data.auth.GitLiveAuthRepository
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import kotlinx.coroutines.launch

//------------------------------------------------------------------#
//                          MainActivity                            #
//----Responsabilidad:----------------------------------------------#
//    - Inicializar Firebase Auth y Credential Manager en Android y #
//      escuchar cambios de sesion para montar App                  #
//------------------------------------------------------------------#

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val authRepo = remember { GitLiveAuthRepository() }
            val googleAuth = remember { AndroidGoogleAuthService(this@MainActivity) }
            val scope = rememberCoroutineScope()
            var userId by remember { mutableStateOf(Firebase.auth.currentUser?.uid) }

            LaunchedEffect(Unit) {
                Firebase.auth.authStateChanged.collect { user -> userId = user?.uid }
            }

            App(
                userId = userId,
                onLogout = { scope.launch { Firebase.auth.signOut() } },
                onLoginSuccess = { userId = Firebase.auth.currentUser?.uid },
                authRepository = authRepo,
                googleAuthService = googleAuth
            )
        }
    }
}
