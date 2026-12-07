package com.example.stancetrees.platform

import android.os.Environment
import java.io.File
import java.io.FileOutputStream

//------------------------------------------------------------------#
//                       FileSaver (Android)                        #
//----Responsabilidad:----------------------------------------------#
//    - Guardar archivos ZIP en el directorio publico de Descargas  #
//------------------------------------------------------------------#

actual fun saveFileToDownloads(filename: String, data: ByteArray) {
    val path = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    val file = File(path, filename)
    FileOutputStream(file).use { stream -> stream.write(data) }
    println("Android: Archivo guardado en ${file.absolutePath}")
}
