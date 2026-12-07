package com.example.stancetrees.shared

import kotlinx.serialization.Serializable

//------------------------------------------------------------------#
//                         TreeVisualData                           #
//----Responsabilidad:----------------------------------------------#
//    - Almacenar las coordenadas 2D, colores, aristas y evolucion  #
//      temporal del arbol para renderizado interactivo             #
//------------------------------------------------------------------#

@Serializable
data class TreeVisualData(
    val count: Int,
    val ids: List<Int>,
    val x: List<Float>,
    val y: List<Float>,
    val c: List<Float>,
    val s: List<Float> = emptyList(),
    val l: List<Int>,
    val title: String = "",
    val timelineLabels: List<String> = emptyList(),
    val sizesOverTime: List<List<Float>> = emptyList(),
    val colorsOverTime: List<List<Float>> = emptyList(),
    val densities: List<Float> = emptyList()
)

//------------------------------------------------------------------#
//                          BranchSummary                           #
//----Responsabilidad:----------------------------------------------#
//    - Resumir una rama principal del arbol con su peso y postura  #
//------------------------------------------------------------------#

@Serializable
data class BranchSummary(
    val nodeId: Int,
    val label: String,
    val tweetCount: Int,
    val percentage: Float,
    val avgStance: Float
)
