package com.example.stancetrees.shared

import kotlinx.serialization.Serializable

//------------------------------------------------------------------#
//                              Node                                #
//----Responsabilidad:----------------------------------------------#
//    - Representar un nodo del arbol jerarquico de opiniones       #
//    - Modelar tanto ramas internas como topicos hoja y respuestas #
//------------------------------------------------------------------#

@Serializable
data class Node(
    val id: Int,
    val type: String? = null,
    val name: String? = null,
    val child_left: Int? = null,
    val child_right: Int? = null,
    val level_relative: Int? = null,
    val argument: String? = null,
    val stance: String? = null,
    val color: Double? = null,
    val child_left_name: String? = null,
    val child_right_name: String? = null,
    val distance: Double? = null,
    val topics: List<Int>? = null,
    val op1: String? = null,
    val op2: String? = null,
    val op3: String? = null
)

//------------------------------------------------------------------#
//                          NodeResponse                            #
//----Responsabilidad:----------------------------------------------#
//    - Transportar el subarbol devuelto por el endpoint jerarquico #
//------------------------------------------------------------------#

@Serializable
data class NodeResponse(
    val root: Node,
    val descendants: List<Node>
)
