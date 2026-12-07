package com.example.stancetrees.config

import java.io.File
import java.util.Properties

//------------------------------------------------------------------#
//                          JvmAppConfig                            #
//----Responsabilidad:----------------------------------------------#
//    - Cargar propiedades y credenciales externas desde            #
//      polviz.properties o variables de entorno evitando hardcoding#
//------------------------------------------------------------------#

object JvmAppConfig {

    private const val DEFAULT_LOCAL_URL = "http://127.0.0.1:8000"
    private val properties: Properties by lazy { loadProperties() }

    private fun loadProperties(): Properties {
        val props = Properties()
        val candidates = listOf(File("polviz.properties"), File("../polviz.properties"))
        candidates.firstOrNull { it.exists() && it.isFile }?.inputStream()?.use { props.load(it) }
        return props
    }

    // Obtiene una propiedad obligatoria segun Diseno por Contrato
    fun requireProperty(key: String): String {
        val value = getProperty(key)
        check(!value.isNullOrBlank()) {
            "Missing required configuration '$key' in polviz.properties or environment variables."
        }
        return value
    }

    // Busca la clave primero en variables de entorno y luego en polviz.properties
    fun getProperty(key: String): String? {
        return System.getenv(key)?.takeIf { it.isNotBlank() }
            ?: properties.getProperty(key)?.takeIf { it.isNotBlank() }
    }

    fun resolveBaseUrl(): String = getProperty("POLVIZ_API_URL") ?: DEFAULT_LOCAL_URL
}

actual fun resolveApiBaseUrl(): String = JvmAppConfig.resolveBaseUrl()
