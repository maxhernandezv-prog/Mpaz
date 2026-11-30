package com.duoc.mpazpro.network

data class RegistroProgresoDto(
    val idRegistro: Long? = null,
    val estudianteNombre: String = "Estudiante",
    val asignatura: String = "",
    val unidadTitulo: String = "",
    val correctas: Int = 0,
    val totalPreguntas: Int = 0,
    val nota: Double = 1.0,
    val aprobado: Boolean = false,
    val fecha: String = ""
)