package com.duoc.mpazpro.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CalificacionUnidadDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(calificacion: CalificacionUnidad): Long

    @Query("SELECT * FROM calificaciones_unidad ORDER BY idRegistro DESC")
    fun obtenerTodas(): Flow<List<CalificacionUnidad>>

    @Query("SELECT * FROM calificaciones_unidad WHERE sincronizado = 0")
    suspend fun obtenerPendientes(): List<CalificacionUnidad>

    @Query("UPDATE calificaciones_unidad SET sincronizado = 1 WHERE idRegistro = :id")
    suspend fun marcarSincronizada(id: Long)
}