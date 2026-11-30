package com.duoc.mpazpro.network

data class UnidadDto(
    val idUnidad: Long? = null,
    val idAsignatura: Long? = null,
    val asignaturaNombre: String? = null,
    val titulo: String = "",
    val descripcion: String = "",
    val contenido: String = "",
    val preguntasJson: String? = "",
    val estado: String = "En revisión",
    val observacionUtp: String = ""
)