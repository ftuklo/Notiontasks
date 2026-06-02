package com.example.notiontasks.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.*

interface NotionApiService {
    @Headers("Notion-Version: 2022-06-28")
    @POST("databases/{database_id}/query")
    suspend fun queryDatabase(
        @Header("Authorization") authHeader: String,
        @Path("database_id") databaseId: String
    ): NotionResponse

    @Headers("Notion-Version: 2022-06-28")
    @GET("databases/{database_id}")
    suspend fun getDatabase(
        @Header("Authorization") authHeader: String,
        @Path("database_id") databaseId: String
    ): DatabaseMetadata

    @Headers("Notion-Version: 2022-06-28")
    @PATCH("pages/{page_id}")
    suspend fun updatePage(
        @Header("Authorization") authHeader: String,
        @Path("page_id") pageId: String,
        @Body request: UpdatePageRequest
    )

    @Headers("Notion-Version: 2022-06-28")
    @POST("pages")
    suspend fun createPage(
        @Header("Authorization") authHeader: String,
        @Body request: CreatePageRequest
    ): NotionPage

    @Headers("Notion-Version: 2022-06-28")
    @PATCH("databases/{database_id}")
    suspend fun updateDatabase(
        @Header("Authorization") authHeader: String,
        @Path("database_id") databaseId: String,
        @Body request: UpdateDatabaseRequest
    )

    @Headers("Notion-Version: 2022-06-28")
    @GET("users")
    suspend fun listUsers(
        @Header("Authorization") authHeader: String
    ): UsersResponse

    @Headers("Notion-Version: 2022-06-28")
    @POST("search")
    suspend fun search(
        @Header("Authorization") authHeader: String,
        @Body request: SearchRequest
    ): NotionResponse
}

@Serializable
data class SearchRequest(
    val query: String,
    val filter: SearchFilter? = null,
    val page_size: Int = 100,
    val start_cursor: String? = null
)

@Serializable
data class SearchFilter(
    val value: String,
    val property: String
)

@Serializable
data class DatabaseMetadata(
    val id: String? = null,
    val title: List<RichText>? = null,
    val properties: Map<String, DatabasePropertyMetadata>
)

@Serializable
data class DatabasePropertyMetadata(
    val type: String,
    val select: SelectMetadata? = null,
    val multi_select: SelectMetadata? = null,
    val status: StatusMetadata? = null
)

@Serializable
data class SelectMetadata(
    val options: List<SelectOption>
)

@Serializable
data class StatusMetadata(
    val options: List<SelectOption>
)

@Serializable
data class UsersResponse(
    val results: List<Person>
)

@Serializable
data class CreatePageRequest(
    val parent: Parent,
    val properties: JsonObject
)

@Serializable
data class Parent(
    val database_id: String
)

@Serializable
data class PropertyValue(
    val title: List<TitleText>? = null,
    val checkbox: Boolean? = null
)

@Serializable
data class TitleText(
    val text: TextContent
)

@Serializable
data class UpdatePageRequest(
    val properties: JsonObject? = null,
    val archived: Boolean? = null
)

@Serializable
data class UpdateProperty(
    val checkbox: Boolean? = null
)

@Serializable
data class UpdateDatabaseRequest(
    val properties: JsonObject
)

@Serializable
data class DatabasePropertyDefinition(
    val checkbox: JsonObject? = null,
    val date: JsonObject? = null,
    val rich_text: JsonObject? = null,
    val number: JsonObject? = null
)
