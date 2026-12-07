package com.example.stancetrees.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.multiplatform.webview.request.RequestInterceptor
import com.multiplatform.webview.request.WebRequest
import com.multiplatform.webview.request.WebRequestInterceptResult
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.WebViewNavigator
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.multiplatform.webview.web.rememberWebViewState
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

//------------------------------------------------------------------#
//                       GlobeWebView (iOS)                         #
//----Responsabilidad:----------------------------------------------#
//    - Renderizar el globo 3D en iOS y derivar enlaces externos    #
//      de X/Twitter mediante UIApplication.openURL                 #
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
                    val nsUrl = NSURL.URLWithString(reqUrl)
                    if (nsUrl != null) {
                        UIApplication.sharedApplication.openURL(nsUrl)
                    }
                    return WebRequestInterceptResult.Reject
                }
                return WebRequestInterceptResult.Allow
            }
        }
    )
    WebView(state = webViewState, navigator = navigator, modifier = modifier)
}
