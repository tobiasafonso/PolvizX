package com.example.stancetrees

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import com.example.stancetrees.data.auth.GitLiveAuthRepository
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import kotlinx.coroutines.launch

//------------------------------------------------------------------#
//                      MainViewController (iOS)                    #
//----Responsabilidad:----------------------------------------------#
//    - Exponer el ViewController Compose a SwiftUI conectando      #
//      GitLiveAuthRepository e IosGoogleAuthService                #
//------------------------------------------------------------------#

fun MainViewController() = ComposeUIViewController {
    var iosUserId by remember { mutableStateOf(Firebase.auth.currentUser?.uid) }
    val scope = rememberCoroutineScope()
    val authRepo = remember { GitLiveAuthRepository() }
    val googleAuth = remember { IosGoogleAuthService() }

    LaunchedEffect(Unit) {
        Firebase.auth.authStateChanged.collect { user -> iosUserId = user?.uid }
    }

    App(
        userId = iosUserId,
        onLogout = { scope.launch { Firebase.auth.signOut(); iosUserId = null } },
        onLoginSuccess = { iosUserId = Firebase.auth.currentUser?.uid },
        authRepository = authRepo,
        googleAuthService = googleAuth
    )
}
