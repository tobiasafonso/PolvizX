package com.example.stancetrees.platform

import kotlinx.browser.document
import org.khronos.webgl.Int8Array
import org.w3c.dom.HTMLAnchorElement
import org.w3c.dom.url.URL
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag

//------------------------------------------------------------------#
//                         FileSaver (JS)                           #
//----Responsabilidad:----------------------------------------------#
//    - Disparar la descarga de un Blob ZIP desde el navegador web  #
//------------------------------------------------------------------#

actual fun saveFileToDownloads(filename: String, data: ByteArray) {
    val arrayBuffer = Int8Array(data.toTypedArray())
    val blob = Blob(arrayOf(arrayBuffer), BlobPropertyBag(type = "application/zip"))
    val url = URL.createObjectURL(blob)
    val link = document.createElement("a") as HTMLAnchorElement
    link.href = url
    link.download = filename

    document.body?.appendChild(link)
    link.click()
    document.body?.removeChild(link)
    URL.revokeObjectURL(url)
}
