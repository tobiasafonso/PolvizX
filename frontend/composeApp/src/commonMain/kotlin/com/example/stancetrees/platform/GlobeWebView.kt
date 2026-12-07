package com.example.stancetrees.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

//------------------------------------------------------------------#
//                          GlobeWebView                            #
//----Responsabilidad:----------------------------------------------#
//    - Definir el contrato multiplataforma para embeber el globo   #
//      interactivo 3D servido por el backend                       #
//------------------------------------------------------------------#

@Composable
expect fun GlobeWebView(url: String, modifier: Modifier)
