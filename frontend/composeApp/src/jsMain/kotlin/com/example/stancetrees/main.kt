package com.example.stancetrees

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.example.stancetrees.data.auth.JsAuthRepository
import com.example.stancetrees.data.auth.JsFirebaseInterop
import com.example.stancetrees.data.auth.JsGoogleAuthService
import kotlinx.browser.document
import kotlinx.coroutines.launch
import org.jetbrains.skiko.wasm.onWasmReady

//------------------------------------------------------------------#
//                           Main (Web JS)                          #
//----Responsabilidad:----------------------------------------------#
//    - Configurar el viewport web, inicializar Firebase JS SDK y   #
//      montar la aplicacion multiplataforma                        #
//------------------------------------------------------------------#

private fun initializeFirebaseWeb() {
    val firebaseApp = JsFirebaseInterop.appModule()
    val apps = firebaseApp.getApps()
    if ((apps.length as Int) > 0) return

    val config = js("({})")
    config.apiKey = "AIzaSyC2Th7-QnmMI68zUy9y0x68cimrFCTJcVY"
    config.authDomain = "stancetrees.firebaseapp.com"
    config.projectId = "stancetrees"
    config.storageBucket = "stancetrees.firebasestorage.app"
    config.appId = "1:500582503704:web:a52e69cf0f3abcef6a7a6d"
    firebaseApp.initializeApp(config)
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val style = document.createElement("style")
    style.innerHTML = "html, body { width: 100%; height: 100%; margin: 0; padding: 0; overflow: hidden; }"
    document.head?.appendChild(style)
    initializeFirebaseWeb()

    onWasmReady {
        ComposeViewport(document.body!!) {
            var webUserId by remember { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()
            val authRepo = remember { JsAuthRepository() }
            val googleAuth = remember { JsGoogleAuthService() }

            LaunchedEffect(Unit) {
                val authModule = JsFirebaseInterop.authModule()
                val auth = authModule.getAuth()
                authModule.onAuthStateChanged(auth) { user: dynamic ->
                    webUserId = if (user != null) user.uid as String else null
                }
            }

            App(
                userId = webUserId,
                onLogout = { scope.launch { authRepo.signOut() } },
                onLoginSuccess = {
                    val user: dynamic = JsFirebaseInterop.authModule().getAuth().currentUser
                    if (user != null) webUserId = user.uid as String
                },
                authRepository = authRepo,
                googleAuthService = googleAuth
            )
        }
    }
}
