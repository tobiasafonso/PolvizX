package com.example.stancetrees.platform

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.multiplatform.webview.request.RequestInterceptor
import com.multiplatform.webview.request.WebRequest
import com.multiplatform.webview.request.WebRequestInterceptResult
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.WebViewNavigator
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.multiplatform.webview.web.rememberWebViewState

//------------------------------------------------------------------#
//                      GlobeWebView (Android)                      #
//----Responsabilidad:----------------------------------------------#
//    - Renderizar el globo 3D en Android y abrir enlaces externos  #
//      de X/Twitter mediante Intent                                #
//------------------------------------------------------------------#

@Composable
actual fun GlobeWebView(url: String, modifier: Modifier) {
    val context = LocalContext.current
    val webViewState = rememberWebViewState(url)
    webViewState.webSettings.apply {
        isJavaScriptEnabled = true
        androidWebSettings.domStorageEnabled = true
    }
    val navigator = rememberWebViewNavigator(
        requestInterceptor = object : RequestInterceptor {
            override fun onInterceptUrlRequest(
                request: WebRequest,
                navigator: WebViewNavigator
            ): WebRequestInterceptResult {
                val reqUrl = request.url
                if (reqUrl.contains("twitter.com") || reqUrl.contains("x.com")) {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(reqUrl)))
                    return WebRequestInterceptResult.Reject
                }
                return WebRequestInterceptResult.Allow
            }
        }
    )
    WebView(state = webViewState, navigator = navigator, modifier = modifier)
}
