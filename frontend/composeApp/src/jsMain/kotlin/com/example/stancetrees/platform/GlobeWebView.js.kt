package com.example.stancetrees.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import kotlinx.browser.window

//------------------------------------------------------------------#
//                        GlobeWebView (JS)                         #
//----Responsabilidad:----------------------------------------------#
//    - Abrir la vista 3D del globo en una pestana del navegador    #
//------------------------------------------------------------------#

@Composable
actual fun GlobeWebView(url: String, modifier: Modifier) {
    LaunchedEffect(url) {
        window.open(url, "_blank")
    }
}
