package com.example.stancetrees.data.auth

import com.example.stancetrees.config.JvmAppConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.Parameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.awt.Desktop
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder

//------------------------------------------------------------------#
//                     DesktopGoogleAuthService                     #
//----Responsabilidad:----------------------------------------------#
//    - Ejecutar el flujo OAuth 2.0 loopback en navegador para      #
//      obtener un Google ID Token en escritorio JVM                #
//------------------------------------------------------------------#

@Serializable
private data class GoogleTokenResponse(
    val id_token: String? = null,
    val access_token: String? = null,
    val error: String? = null
)

class DesktopGoogleAuthService(
    private val httpClient: HttpClient,
    private val clientId: String = JvmAppConfig.requireProperty("GOOGLE_CLIENT_ID"),
    private val clientSecret: String = JvmAppConfig.requireProperty("GOOGLE_CLIENT_SECRET")
) : GoogleAuthService {

    // Abre el navegador en la pantalla de consentimiento y espera el callback local
    override suspend fun signIn(): String? = withContext(Dispatchers.IO) {
        ServerSocket(0).use { server ->
            server.soTimeout = 120_000
            val redirectUri = "http://127.0.0.1:${server.localPort}"
            openBrowser(buildAuthUrl(redirectUri))

            val authCode = awaitAuthorizationCode(server) ?: return@withContext null
            exchangeCodeForTokens(authCode, redirectUri).id_token
        }
    }

    override suspend fun signOut() = Unit

    private fun buildAuthUrl(redirectUri: String): String {
        return "https://accounts.google.com/o/oauth2/v2/auth?" +
            "client_id=$clientId&redirect_uri=$redirectUri&" +
            "response_type=code&scope=openid%20email%20profile&" +
            "access_type=offline&prompt=select_account"
    }

    private fun openBrowser(authUrl: String) {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(authUrl))
        } else {
            Runtime.getRuntime().exec(arrayOf("xdg-open", authUrl))
        }
    }

    private fun awaitAuthorizationCode(server: ServerSocket): String? {
        while (true) {
            server.accept().use { socket ->
                val requestLine = readHttpRequestLine(socket)
                val code = extractCode(requestLine)
                if (code != null || requestLine.contains("error=")) {
                    writeHtmlResponse(socket, success = code != null)
                    return code
                }
                val notFound = "HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n"
                socket.getOutputStream().write(notFound.toByteArray())
            }
        }
    }

    private fun readHttpRequestLine(socket: Socket): String {
        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
        val requestLine = reader.readLine() ?: ""
        while (reader.ready()) {
            val header = reader.readLine()
            if (header.isNullOrBlank()) break
        }
        return requestLine
    }

    private fun writeHtmlResponse(socket: Socket, success: Boolean) {
        val statusText = if (success) "Login successful!" else "Login failed."
        val bodyStyle = "font-family:sans-serif;text-align:center;padding:60px;background:#0F172A;color:#F1F5F9;"
        val html = """
            <html><body style="$bodyStyle">
            <h2 style="color:#4DB6AC;">$statusText</h2>
            <p>You can close this tab and return to StanceTrees.</p>
            </body></html>
        """.trimIndent()
        val payload = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${html.toByteArray().size}\r\nConnection: close\r\n\r\n$html"
        socket.getOutputStream().write(payload.toByteArray())
    }

    private fun extractCode(requestLine: String): String? {
        val rawCode = Regex("[?&]code=([^&\\s]+)").find(requestLine)?.groupValues?.get(1) ?: return null
        return URLDecoder.decode(rawCode, "UTF-8")
    }

    private suspend fun exchangeCodeForTokens(code: String, redirectUri: String): GoogleTokenResponse {
        val response = httpClient.post("https://oauth2.googleapis.com/token") {
            setBody(FormDataContent(Parameters.build {
                append("code", code)
                append("client_id", clientId)
                append("client_secret", clientSecret)
                append("redirect_uri", redirectUri)
                append("grant_type", "authorization_code")
            }))
        }
        return response.body()
    }
}
