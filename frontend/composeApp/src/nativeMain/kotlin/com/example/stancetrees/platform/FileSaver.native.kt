package com.example.stancetrees.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithBytes
import platform.Foundation.writeToURL

//------------------------------------------------------------------#
//                       FileSaver (Native/iOS)                     #
//----Responsabilidad:----------------------------------------------#
//    - Guardar archivos ZIP descargados en el directorio Documents #
//      del sandbox de la app iOS                                   #
//------------------------------------------------------------------#

@OptIn(ExperimentalForeignApi::class)
actual fun saveFileToDownloads(filename: String, data: ByteArray) {
    val urls = NSFileManager.defaultManager.URLsForDirectory(NSDocumentDirectory, NSUserDomainMask)
    val documentsUrl = urls.first() as? NSURL
        ?: error("No se pudo resolver el directorio Documents en iOS")
    val fileUrl = documentsUrl.URLByAppendingPathComponent(filename)
        ?: error("No se pudo construir la ruta destino para $filename")

    val nsData = data.usePinned { pinned ->
        NSData.dataWithBytes(pinned.addressOf(0), data.size.toULong())
    }
    if (!nsData.writeToURL(fileUrl, true)) {
        error("No se pudo escribir el archivo en ${fileUrl.path}")
    }
    println("iOS: Guardado en ${fileUrl.path}")
}
