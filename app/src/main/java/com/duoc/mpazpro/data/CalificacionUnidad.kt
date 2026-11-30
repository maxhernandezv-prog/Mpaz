package com.duoc.mpazpro.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "calificaciones_unidad")
data class CalificacionUnidad(
    @PrimaryKey(autoGenerate = true)
    val idRegistro: Long = 0,
    val estudianteNombre: String = "Estudiante",
    val asignatura: String,
    val unidadTitulo: String,
    val correctas: Int,
    val totalPreguntas: Int,
    val nota: Double,
    val aprobado: Boolean,
    val fecha: String,
    val sincronizado: Boolean = false
)