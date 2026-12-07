package com.example.stancetrees.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.kdroidfilter.webview.request.RequestInterceptor
import io.github.kdroidfilter.webview.request.WebRequest
import io.github.kdroidfilter.webview.request.WebRequestInterceptResult
import io.github.kdroidfilter.webview.web.WebView
import io.github.kdroidfilter.webview.web.WebViewNavigator
import io.github.kdroidfilter.webview.web.rememberWebViewNavigator
import io.github.kdroidfilter.webview.web.rememberWebViewState
import java.awt.Desktop
import java.net.URI

//------------------------------------------------------------------#
//                       GlobeWebView (JVM)                         #
//----Responsabilidad:----------------------------------------------#
//    - Renderizar el globo 3D en escritorio y derivar enlaces de   #
//      X/Twitter al navegador externo del sistema operativo        #
//------------------------------------------------------------------#

@Composable
actual fun GlobeWebView(url: String, modifier: Modifier) {
    val webViewState = rememberWebViewState(url)
    val navigator = rememberWebViewNavigator(
        requestInterceptor = object : RequestInterceptor {
            override fun onInterceptUrlRequest(
                request: WebRequest,
                navigator: WebViewNavigator
            ): WebRequestInterceptResult {
                val reqUrl = request.url
                if (reqUrl.contains("twitter.com") || reqUrl.contains("x.com")) {
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().browse(URI(reqUrl))
                    }
                    return WebRequestInterceptResult.Reject
                }
                return WebRequestInterceptResult.Allow
            }
        }
    )
    WebView(state = webViewState, navigator = navigator, modifier = modifier)
}
