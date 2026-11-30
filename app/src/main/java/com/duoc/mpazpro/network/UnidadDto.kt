package com.duoc.mpazpro.network

data class UnidadDto(
    val idUnidad: Long? = null,
    val idAsignatura: Long? = null,
    val asignaturaNombre: String,
    val titulo: String,
    val descripcion: String,
    val contenido: String,
    val estado: String = "En revisión",
    val observacionUtp: String = ""
)
