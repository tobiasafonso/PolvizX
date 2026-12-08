package com.example.stancetrees.data.model

import kotlinx.serialization.Serializable

//------------------------------------------------------------------#
//                          TreeApiModels                           #
//----Responsabilidad:----------------------------------------------#
//    - Definir los DTOs y referencias de arbol para comunicarse    #
//      con la API REST del backend y con oEmbed de X/Twitter       #
//------------------------------------------------------------------#

enum class TreeSource { PRIVATE, PUBLIC }

// Agrupa usuario, nombre de archivo y origen evitando pasar 3 parametros sueltos
data class TreeReference(
    val userId: String,
    val fileName: String,
    val source: TreeSource = TreeSource.PRIVATE
) {
    val isPublic: Boolean get() = source == TreeSource.PUBLIC
    val ownerId: String get() = if (isPublic) "public" else userId
}

@Serializable
data class UploadResponse(
    val task_id: String,
    val queue_position: Int = 1
)

@Serializable
data class StatusResponse(
    val status: String,
    val progress: Int = 0,
    val message: String? = null,
    val error: String? = null,
    val result_path: String? = null,
    val queue_position: Int? = null
)

@Serializable
data class UserTreesResponse(
    val user_id: String,
    val files: List<String>
)

@Serializable
data class PublicTreesResponse(
    val files: List<String>
)

@Serializable
data class SubTopicDetails(
    val id: Int,
    val name: String,
    val stance: String,
    val argument: String,
    val op1: String? = null,
    val op2: String? = null,
    val op3: String? = null
)

@Serializable
data class NodeDetailsResponse(
    val id: Int,
    val type: String,
    val name: String,
    val topics: List<Int>? = null,
    val child_left: Int? = null,
    val child_right: Int? = null,
    val argument: String? = null,
    val stance: String? = null,
    val op1: String? = null,
    val op2: String? = null,
    val op3: String? = null,
    val sub_topics: List<SubTopicDetails>? = null
)

@Serializable
data class SearchResult(
    val query: String,
    val total_hits: Int,
    val matching_topic_ids: List<Int>
)

@Serializable
data class CsvMappingConfig(
    val textColumn: String,
    val stanceColumn: String? = null,
    val latitudeColumn: String? = null,
    val longitudeColumn: String? = null,
    val proValues: List<String> = emptyList(),
    val antiValues: List<String> = emptyList(),
    val isTwitterDataset: Boolean = false,
    val tweetIdColumn: String? = null,
    val stanceTarget: String? = null
)

@Serializable
data class NodeItem(
    val text: String,
    val stance: Double? = null,
    val tweet_id: String? = null
)

@Serializable
data class NodeItemsResponse(
    val is_twitter: Boolean,
    val items: List<NodeItem>
)

@Serializable
data class OEmbedResponse(
    val author_name: String? = null,
    val author_url: String? = null,
    val html: String? = null
)

sealed interface OEmbedResult {
    data class Success(val response: OEmbedResponse) : OEmbedResult
    object Deleted : OEmbedResult
    data class TransientError(val message: String) : OEmbedResult
}
