package com.example.stancetrees.data.repository

import com.example.stancetrees.config.ApiConfig
import com.example.stancetrees.data.model.CsvMappingConfig
import com.example.stancetrees.data.model.NodeDetailsResponse
import com.example.stancetrees.data.model.NodeItemsResponse
import com.example.stancetrees.data.model.PublicTreesResponse
import com.example.stancetrees.data.model.SearchResult
import com.example.stancetrees.data.model.StatusResponse
import com.example.stancetrees.data.model.TreeReference
import com.example.stancetrees.data.model.UploadResponse
import com.example.stancetrees.data.model.UserTreesResponse
import com.example.stancetrees.shared.NodeResponse
import com.example.stancetrees.shared.TreeVisualData
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.onUpload
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlinx.serialization.json.Json

//------------------------------------------------------------------#
//                        HttpTreeRepository                        #
//----Responsabilidad:----------------------------------------------#
//    - Implementar TreeRepository contra la API FastAPI via Ktor   #
//    - Cumplir Diseno por Contrato propagando errores sin mocks    #
//------------------------------------------------------------------#

class HttpTreeRepository(
    private val client: HttpClient,
    private val baseUrl: String = ApiConfig.baseUrl
) : TreeRepository {

    // Verifica postcondicion HTTP 2xx o lanza excepcion explicita segun DbC
    private suspend fun ensureSuccess(response: HttpResponse, action: String): HttpResponse {
        if (!response.status.isSuccess()) {
            val detail = response.bodyAsText()
            throw IllegalStateException("Failed to $action (HTTP ${response.status.value}): $detail")
        }
        return response
    }

    override fun getGlobeUrl(tree: TreeReference): String {
        return if (tree.isPublic) {
            "$baseUrl/public/globe/${tree.fileName}"
        } else {
            "$baseUrl/globe/${tree.userId}/${tree.fileName}"
        }
    }

    override suspend fun uploadDataset(
        fileBytes: ByteArray,
        fileName: String,
        userId: String,
        stage: Int,
        columnMapping: CsvMappingConfig?,
        onUploadProgress: (Float) -> Unit
    ): UploadResponse {
        val response = client.submitFormWithBinaryData(
            url = "$baseUrl/upload-dataset",
            formData = formData {
                append("user_id", userId)
                append("stage", stage.toString())
                if (columnMapping != null) {
                    val encoded = Json.encodeToString(CsvMappingConfig.serializer(), columnMapping)
                    append("mapping_config", encoded)
                }
                append("file", fileBytes, Headers.build {
                    val mimeType = if (fileName.endsWith(".zip")) "application/zip" else "text/csv"
                    append(HttpHeaders.ContentType, mimeType)
                    append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                })
            }
        ) {
            onUpload { bytesSent, totalBytes ->
                val total = totalBytes?.takeIf { it > 0L } ?: fileBytes.size.toLong()
                if (total > 0) {
                    val fraction = (bytesSent.toDouble() / total.toDouble()).coerceIn(0.0, 1.0)
                    onUploadProgress(fraction.toFloat())
                }
            }
        }
        ensureSuccess(response, "upload dataset")
        onUploadProgress(1.0f)
        return response.body()
    }

    override suspend fun checkStatus(taskId: String): StatusResponse {
        return ensureSuccess(client.get("$baseUrl/status/$taskId"), "check task status").body()
    }

    // Devuelve la lista ordenada de arboles del usuario desde el servidor
    override suspend fun getUserTrees(userId: String): List<String> {
        val response = ensureSuccess(client.get("$baseUrl/user/$userId/trees"), "load user trees")
        return response.body<UserTreesResponse>().files
    }

    // Devuelve la lista de arboles publicados en el catalogo comunitario
    override suspend fun getPublicTrees(): List<String> {
        val response = ensureSuccess(client.get("$baseUrl/public/trees"), "load public trees")
        return response.body<PublicTreesResponse>().files
    }

    override suspend fun downloadTree(tree: TreeReference): ByteArray {
        val url = "$baseUrl/user/${tree.ownerId}/download/${tree.fileName}"
        return ensureSuccess(client.get(url), "download tree").body()
    }

    override suspend fun renameTree(userId: String, oldName: String, newName: String) {
        val response = client.submitForm(
            url = "$baseUrl/user/$userId/rename",
            formParameters = parameters {
                append("old_name", oldName)
                append("new_name", newName)
            }
        )
        ensureSuccess(response, "rename tree")
    }

    override suspend fun publishTree(userId: String, fileName: String) {
        ensureSuccess(client.post("$baseUrl/user/$userId/publish/$fileName"), "publish tree")
    }

    override suspend fun unpublishTree(userId: String, fileName: String) {
        ensureSuccess(client.delete("$baseUrl/user/$userId/unpublish/$fileName"), "unpublish tree")
    }

    override suspend fun getTreeVisualData(tree: TreeReference): TreeVisualData {
        val url = if (tree.isPublic) {
            "$baseUrl/public/visualize/${tree.fileName}"
        } else {
            "$baseUrl/user/${tree.userId}/visualize/${tree.fileName}"
        }
        return ensureSuccess(client.get(url), "load tree visualization").body()
    }

    override suspend fun getNodeHierarchy(
        tree: TreeReference,
        nodeId: Int,
        levels: String
    ): NodeResponse {
        val url = if (tree.isPublic) {
            "$baseUrl/public/node_hierarchy/${tree.fileName}/$nodeId?levels=$levels"
        } else {
            "$baseUrl/user/${tree.userId}/node_hierarchy/${tree.fileName}/$nodeId?levels=$levels"
        }
        return ensureSuccess(client.get(url), "load hierarchy for node #$nodeId").body()
    }

    override suspend fun getNodeDetails(tree: TreeReference, nodeId: Int): NodeDetailsResponse {
        val url = "$baseUrl/user/${tree.ownerId}/node_details/${tree.fileName}/$nodeId"
        return ensureSuccess(client.get(url), "load details for node #$nodeId").body()
    }

    override suspend fun searchTweets(tree: TreeReference, query: String): SearchResult {
        val response = client.get("$baseUrl/user/${tree.ownerId}/search/${tree.fileName}") {
            parameter("q", query)
        }
        return ensureSuccess(response, "search tweets").body()
    }

    override suspend fun getNodeItems(tree: TreeReference, nodeId: Int): NodeItemsResponse {
        val url = "$baseUrl/user/${tree.ownerId}/node_items/${tree.fileName}/$nodeId"
        return ensureSuccess(client.get(url), "load items for node #$nodeId").body()
    }
}
