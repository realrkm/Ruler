package com.ruler.ar.domain.serialization

import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

/**
 * Type-safe, reflection-free JSON codec for polymorphic [SceneItem] lists and v1 point migration.
 */
object SceneJsonCodec {

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "itemType"
        prettyPrint = false
    }

    val prettyJson: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "itemType"
        prettyPrint = true
    }

    fun encodeItems(items: List<SceneItem>, pretty: Boolean = false): String {
        val serializer = ListSerializer(SceneItem.serializer())
        return if (pretty) prettyJson.encodeToString(serializer, items)
        else json.encodeToString(serializer, items)
    }

    fun decodeItems(rawJson: String): List<SceneItem> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(SceneItem.serializer()), rawJson)
        }.getOrElse { emptyList() }
    }

    /**
     * Converts a legacy v1 `measurement_sessions` row into a v2 [SceneItem] list.
     */
    fun migrateLegacyV1Points(
        name: String,
        modeName: String,
        pointsJson: String,
        createdAtMillis: Long
    ): List<SceneItem> {
        val pts = runCatching {
            val arr = json.parseToJsonElement(pointsJson).jsonArray
            arr.mapNotNull { elem ->
                val obj = elem.jsonObject
                val x = obj["x"]?.jsonPrimitive?.floatOrNull ?: return@mapNotNull null
                val y = obj["y"]?.jsonPrimitive?.floatOrNull ?: return@mapNotNull null
                val z = obj["z"]?.jsonPrimitive?.floatOrNull ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
                Point3D(x = x, y = y, z = z, id = id)
            }
        }.getOrDefault(emptyList())

        if (pts.size < 2) return emptyList()

        val item: SceneItem = when (modeName) {
            "AREA" -> if (pts.size >= 3) {
                SceneItem.PolygonArea(label = name, createdAtMillis = createdAtMillis, vertices = pts)
            } else {
                SceneItem.Line(label = name, createdAtMillis = createdAtMillis, start = pts[0], end = pts[1])
            }
            "HEIGHT" -> SceneItem.Height(
                label = name,
                createdAtMillis = createdAtMillis,
                basePoint = pts.first(),
                topPoint = pts.last()
            )
            "RECTANGLE" -> SceneItem.Rectangle(
                label = name,
                createdAtMillis = createdAtMillis,
                corners = SpatialGeometryEngine.buildAxisAlignedRectangleFromOppositeCorners(pts.first(), pts.last())
            )
            else -> if (pts.size == 2) {
                SceneItem.Line(label = name, createdAtMillis = createdAtMillis, start = pts[0], end = pts[1])
            } else {
                SceneItem.Polyline(label = name, createdAtMillis = createdAtMillis, points = pts)
            }
        }
        return listOf(item)
    }
}
