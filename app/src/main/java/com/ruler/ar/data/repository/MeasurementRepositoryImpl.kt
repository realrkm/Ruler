package com.ruler.ar.data.repository

import com.ruler.ar.data.local.MeasurementDao
import com.ruler.ar.data.local.MeasurementEntity
import com.ruler.ar.domain.math.GeometryCalculator
import com.ruler.ar.domain.model.MeasurementMode
import com.ruler.ar.domain.model.MeasurementSegment
import com.ruler.ar.domain.model.MeasurementSession
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.repository.MeasurementRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MeasurementRepositoryImpl @Inject constructor(
    private val dao: MeasurementDao
) : MeasurementRepository {

    override fun observeSessions(): Flow<List<MeasurementSession>> {
        return dao.observeAll().map { entities -> entities.map { it.toDomain() } }
    }

    override suspend fun getSessionById(id: String): MeasurementSession? {
        return dao.getById(id)?.toDomain()
    }

    override suspend fun saveSession(session: MeasurementSession) {
        dao.upsert(session.toEntity())
    }

    override suspend fun deleteSession(id: String) {
        dao.deleteById(id)
    }

    private fun MeasurementEntity.toDomain(): MeasurementSession {
        val points = decodePoints(pointsJson)
        val mode = runCatching { MeasurementMode.valueOf(modeName) }.getOrDefault(MeasurementMode.TAPE)
        val segments = buildSegments(points, closed = mode == MeasurementMode.AREA)
        return MeasurementSession(
            id = id,
            name = name,
            mode = mode,
            points = points,
            segments = segments,
            totalLengthMeters = totalLengthMeters,
            areaSqMeters = areaSqMeters,
            heightMeters = heightMeters,
            rectWidthMeters = rectWidthMeters,
            rectHeightMeters = rectHeightMeters,
            createdAtMillis = createdAtMillis,
            snapshotPath = snapshotPath
        )
    }

    private fun MeasurementSession.toEntity(): MeasurementEntity {
        return MeasurementEntity(
            id = id,
            name = name,
            modeName = mode.name,
            pointsJson = encodePoints(points),
            totalLengthMeters = totalLengthMeters,
            areaSqMeters = areaSqMeters,
            heightMeters = heightMeters,
            rectWidthMeters = rectWidthMeters,
            rectHeightMeters = rectHeightMeters,
            createdAtMillis = createdAtMillis,
            snapshotPath = snapshotPath
        )
    }

    private fun encodePoints(points: List<Point3D>): String {
        val array = JSONArray()
        for (p in points) {
            array.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("x", p.x.toDouble())
                    put("y", p.y.toDouble())
                    put("z", p.z.toDouble())
                }
            )
        }
        return array.toString()
    }

    private fun decodePoints(json: String): List<Point3D> {
        val result = mutableListOf<Point3D>()
        val array = JSONArray(json)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            result.add(
                Point3D(
                    x = obj.getDouble("x").toFloat(),
                    y = obj.getDouble("y").toFloat(),
                    z = obj.getDouble("z").toFloat(),
                    id = obj.optString("id", java.util.UUID.randomUUID().toString())
                )
            )
        }
        return result
    }

    private fun buildSegments(points: List<Point3D>, closed: Boolean): List<MeasurementSegment> {
        if (points.size < 2) return emptyList()
        val segments = mutableListOf<MeasurementSegment>()
        for (i in 0 until points.size - 1) {
            val start = points[i]
            val end = points[i + 1]
            segments.add(
                MeasurementSegment(
                    start = start,
                    end = end,
                    lengthMeters = GeometryCalculator.distance(start, end)
                )
            )
        }
        if (closed && points.size >= 3) {
            segments.add(
                MeasurementSegment(
                    start = points.last(),
                    end = points.first(),
                    lengthMeters = GeometryCalculator.distance(points.last(), points.first())
                )
            )
        }
        return segments
    }
}
