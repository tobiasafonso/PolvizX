package com.example.stancetrees.config

//------------------------------------------------------------------#
//                            ApiConfig                             #
//----Responsabilidad:----------------------------------------------#
//    - Proveer de forma desacoplada la URL base del servidor       #
//    - Delegar en cada plataforma la lectura de configuracion      #
//------------------------------------------------------------------#

expect fun resolveApiBaseUrl(): String

object ApiConfig {
    // URL base resuelta una vez segun entorno/properties
    val baseUrl: String by lazy { resolveApiBaseUrl().trimEnd('/') }
}
