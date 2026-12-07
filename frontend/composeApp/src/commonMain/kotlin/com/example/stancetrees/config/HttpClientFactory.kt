package com.example.stancetrees.config

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

//------------------------------------------------------------------#
//                        HttpClientFactory                         #
//----Responsabilidad:----------------------------------------------#
//    - Centralizar la creacion y configuracion de HttpClient Ktor  #
//    - Evitar clientes HTTP duplicados y timeouts inconsistentes   #
//------------------------------------------------------------------#

object HttpClientFactory {

    private const val CONNECT_TIMEOUT_MS = 30_000L
    private const val SOCKET_TIMEOUT_MS = 300_000L
    private const val REQUEST_TIMEOUT_MS = 600_000L

    val jsonConfig = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    // Construye una instancia configurada para consumir endpoints JSON y subidas
    fun create(): HttpClient = HttpClient {
        install(ContentNegotiation) {
            json(jsonConfig)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            socketTimeoutMillis = SOCKET_TIMEOUT_MS
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }
}
