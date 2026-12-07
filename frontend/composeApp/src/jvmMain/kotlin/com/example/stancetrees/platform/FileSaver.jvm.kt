package com.example.stancetrees.platform

import java.io.File
import java.io.FileOutputStream

//------------------------------------------------------------------#
//                        FileSaver (JVM)                           #
//----Responsabilidad:----------------------------------------------#
//    - Guardar archivos ZIP descargados en la carpeta Downloads    #
//      del usuario en escritorio                                   #
//------------------------------------------------------------------#

actual fun saveFileToDownloads(filename: String, data: ByteArray) {
    val userHome = System.getProperty("user.home")
    val downloadsDir = File(userHome, "Downloads")
    if (!downloadsDir.exists()) downloadsDir.mkdirs()

    val file = File(downloadsDir, filename)
    FileOutputStream(file).use { stream -> stream.write(data) }
    println("Archivo guardado en: ${file.absolutePath}")
}
