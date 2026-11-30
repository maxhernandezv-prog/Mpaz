package com.duoc.mpazpro.network

data class AuthResponse(
    val exito: Boolean,
    val mensaje: String,
    val usuario: UsuarioDto? = null
)
