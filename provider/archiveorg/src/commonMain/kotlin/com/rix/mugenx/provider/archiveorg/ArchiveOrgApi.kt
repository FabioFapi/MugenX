package com.rix.mugenx.provider.archiveorg

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json

/**
 * Ktor client and models for the Internet Archive search and metadata endpoints. Some
 * fields come back as either string or number, handled by a lenient serializer.
 */

class ArchiveOrgApi(
    private val client: HttpClient,
    private val json: Json,
) {
    suspend fun search(
        query: String,
        rows: Int = 25,
        page: Int = 1,
    ): ArchiveSearchResponse {
        val body = client.get("$BASE_URL/advancedsearch.php") {
            listOf("identifier", "title", "year").forEach { parameter("fl[]", it) }
            parameter("output", "json")
            parameter("q", query)
            parameter("rows", rows)
            parameter("page", page)
        }.bodyAsText()
        return json.decodeFromString(ArchiveSearchResponse.serializer(), body)
    }

    suspend fun metadata(identifier: String): ArchiveMetadataResponse {
        val body = client.get("$BASE_URL/metadata/$identifier").bodyAsText()
        return json.decodeFromString(ArchiveMetadataResponse.serializer(), body)
    }

    private companion object {
        const val BASE_URL = "https://archive.org"
    }
}

object FlexibleStringSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("FlexibleString", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: String?) {
        encoder.encodeString(value ?: "")
    }

    override fun deserialize(decoder: Decoder): String? {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        return (jsonDecoder.decodeJsonElement() as? JsonPrimitive)?.contentOrNull
    }
}

@Serializable
data class ArchiveSearchResponse(val response: ArchiveSearchResponseBody)

@Serializable
data class ArchiveSearchResponseBody(
    val docs: List<ArchiveDoc> = emptyList(),
    val numFound: Int = 0,
)

@Serializable
data class ArchiveDoc(
    val identifier: String,
    @Serializable(with = FlexibleStringSerializer::class) val title: String? = null,
    @Serializable(with = FlexibleStringSerializer::class) val year: String? = null,
)

@Serializable
data class ArchiveMetadataResponse(
    val metadata: ArchiveItemMetadata? = null,
    val files: List<ArchiveFile> = emptyList(),
)

@Serializable
data class ArchiveItemMetadata(
    @Serializable(with = FlexibleStringSerializer::class) val title: String? = null,
    @Serializable(with = FlexibleStringSerializer::class) val description: String? = null,
)

@Serializable
data class ArchiveFile(
    val name: String,
    val format: String? = null,
)
