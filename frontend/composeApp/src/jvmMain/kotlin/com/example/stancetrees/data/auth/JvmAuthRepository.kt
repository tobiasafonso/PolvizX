package com.example.stancetrees.data.auth

import com.example.stancetrees.config.JvmAppConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

//------------------------------------------------------------------#
//                       JvmAuthRepository                          #
//----Responsabilidad:----------------------------------------------#
//    - Implementar AuthRepository en escritorio JVM mediante la    #
//      API REST de Firebase Identity Toolkit                       #
//------------------------------------------------------------------#

private const val IDENTITY_TOOLKIT_BASE = "https://identitytoolkit.googleapis.com/v1/accounts"

@Serializable
private data class EmailAuthRequest(
    val email: String,
    val password: String,
    val returnSecureToken: Boolean = true
)

@Serializable
private data class AuthResponse(
    val localId: String? = null,
    val email: String? = null,
    val error: FirebaseRestError? = null
)

@Serializable
private data class FirebaseRestError(val message: String? = null)

@Serializable
private data class ResetRequest(val requestType: String, val email: String)

@Serializable
private data class ResetResponse(val error: FirebaseRestError? = null)

@Serializable
private data class GoogleAuthRequest(
    val postBody: String,
    val requestUri: String = "http://localhost",
    val returnIdpCredential: Boolean = true,
    val returnSecureToken: Boolean = true
)

class JvmAuthRepository(
    private val client: HttpClient,
    private val firebaseApiKey: String = JvmAppConfig.requireProperty("FIREBASE_API_KEY")
) : AuthRepository {

    private var activeUser: AuthUser? = null
    override val currentUser: AuthUser? get() = activeUser

    // Ejecuta una peticion de login/registro/federado contra Identity Toolkit
    private suspend inline fun <reified T> executeAccountAuth(endpoint: String, payload: T): AuthResult {
        return try {
            val resp: AuthResponse = client
                .post("$IDENTITY_TOOLKIT_BASE:$endpoint?key=$firebaseApiKey") {
                    contentType(ContentType.Application.Json)
                    setBody(payload)
                }.body()

            when {
                resp.error != null -> AuthResult.Error(AuthErrorMapper.toFriendlyMessage(resp.error.message))
                resp.localId != null -> {
                    activeUser = AuthUser(resp.localId, resp.email)
                    AuthResult.Success
                }
                else -> AuthResult.Error("Unexpected authentication server response.")
            }
        } catch (e: Exception) {
            AuthResult.Error(AuthErrorMapper.toFriendlyMessage(e.message))
        }
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult {
        return executeAccountAuth("signInWithPassword", EmailAuthRequest(email, password))
    }

    override suspend fun registerWithEmail(email: String, password: String): AuthResult {
        return executeAccountAuth("signUp", EmailAuthRequest(email, password))
    }

    override suspend fun sendPasswordReset(email: String): AuthResult {
        return try {
            val resp: ResetResponse = client
                .post("$IDENTITY_TOOLKIT_BASE:sendOobCode?key=$firebaseApiKey") {
                    contentType(ContentType.Application.Json)
                    setBody(ResetRequest("PASSWORD_RESET", email))
                }.body()

            if (resp.error != null) {
                AuthResult.Error(AuthErrorMapper.toFriendlyMessage(resp.error.message))
            } else {
                AuthResult.Success
            }
        } catch (e: Exception) {
            AuthResult.Error(AuthErrorMapper.toFriendlyMessage(e.message))
        }
    }

    override suspend fun signInWithGoogleToken(idToken: String, accessToken: String?): AuthResult {
        return executeAccountAuth(
            "signInWithIdp",
            GoogleAuthRequest(postBody = "id_token=$idToken&providerId=google.com")
        )
    }

    override suspend fun signOut() {
        activeUser = null
    }
}
