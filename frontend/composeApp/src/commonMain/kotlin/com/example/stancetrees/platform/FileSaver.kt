package com.example.stancetrees.platform

//------------------------------------------------------------------#
//                           FileSaver                              #
//----Responsabilidad:----------------------------------------------#
//    - Definir la operacion multiplataforma para guardar archivos  #
//      descargados en el almacenamiento local del usuario          #
//------------------------------------------------------------------#

expect fun saveFileToDownloads(filename: String, data: ByteArray)
