package com.duoc.mpazpro.network

data class AsignaturaDto(
    val idAsignatura: Long? = null,
    val nombre: String,
    val descripcion: String,
    val publicada: Boolean = false
)
