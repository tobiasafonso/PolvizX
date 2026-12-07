package com.example.stancetrees.data.repository

import com.example.stancetrees.data.model.CsvMappingConfig
import com.example.stancetrees.data.model.NodeDetailsResponse
import com.example.stancetrees.data.model.NodeItemsResponse
import com.example.stancetrees.data.model.SearchResult
import com.example.stancetrees.data.model.StatusResponse
import com.example.stancetrees.data.model.TreeReference
import com.example.stancetrees.data.model.UploadResponse
import com.example.stancetrees.shared.NodeResponse
import com.example.stancetrees.shared.TreeVisualData

//------------------------------------------------------------------#
//                          TreeRepository                          #
//----Responsabilidad:----------------------------------------------#
//    - Definir el contrato abstracto de acceso a datos de arboles  #
//      aplicando Inversion de Dependencias (DIP)                   #
//------------------------------------------------------------------#

interface TreeRepository {

    fun getGlobeUrl(tree: TreeReference): String

    suspend fun uploadDataset(
        fileBytes: ByteArray,
        fileName: String,
        userId: String,
        stage: Int,
        columnMapping: CsvMappingConfig? = null,
        onUploadProgress: (Float) -> Unit
    ): UploadResponse

    suspend fun checkStatus(taskId: String): StatusResponse

    suspend fun getUserTrees(userId: String): List<String>

    suspend fun getPublicTrees(): List<String>

    suspend fun downloadTree(tree: TreeReference): ByteArray

    suspend fun renameTree(userId: String, oldName: String, newName: String)

    suspend fun publishTree(userId: String, fileName: String)

    suspend fun unpublishTree(userId: String, fileName: String)

    suspend fun getTreeVisualData(tree: TreeReference): TreeVisualData

    suspend fun getNodeHierarchy(
        tree: TreeReference,
        nodeId: Int,
        levels: String = "0"
    ): NodeResponse

    suspend fun getNodeDetails(tree: TreeReference, nodeId: Int): NodeDetailsResponse

    suspend fun searchTweets(tree: TreeReference, query: String): SearchResult

    suspend fun getNodeItems(tree: TreeReference, nodeId: Int): NodeItemsResponse
}
