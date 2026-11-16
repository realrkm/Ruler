package com.ruler.ar.domain.repository

import com.ruler.ar.domain.model.MeasurementSession
import kotlinx.coroutines.flow.Flow

interface MeasurementRepository {
    fun observeSessions(): Flow<List<MeasurementSession>>
    suspend fun getSessionById(id: String): MeasurementSession?
    suspend fun saveSession(session: MeasurementSession)
    suspend fun deleteSession(id: String)
}
