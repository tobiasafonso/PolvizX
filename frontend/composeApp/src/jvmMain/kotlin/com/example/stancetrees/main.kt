package com.example.stancetrees

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.example.stancetrees.config.HttpClientFactory
import com.example.stancetrees.data.auth.DesktopGoogleAuthService
import com.example.stancetrees.data.auth.JvmAuthRepository
import kotlinx.coroutines.launch

//------------------------------------------------------------------#
//                         Main (Desktop JVM)                       #
//----Responsabilidad:----------------------------------------------#
//    - Inicializar los servicios de autenticacion de escritorio y  #
//      lanzar la ventana principal liberando recursos al cerrar    #
//------------------------------------------------------------------#

fun main() = application {
    val authHttpClient = remember { HttpClientFactory.create() }
    DisposableEffect(authHttpClient) {
        onDispose { authHttpClient.close() }
    }

    val authRepository = remember(authHttpClient) { JvmAuthRepository(authHttpClient) }
    val googleAuthService = remember(authHttpClient) { DesktopGoogleAuthService(authHttpClient) }
    val scope = rememberCoroutineScope()
    var userId by remember { mutableStateOf(authRepository.currentUser?.uid) }

    Window(onCloseRequest = ::exitApplication, title = "StanceTrees") {
        App(
            userId = userId,
            onLogout = {
                scope.launch {
                    authRepository.signOut()
                    userId = null
                }
            },
            onLoginSuccess = { userId = authRepository.currentUser?.uid },
            authRepository = authRepository,
            googleAuthService = googleAuthService
        )
    }
}
