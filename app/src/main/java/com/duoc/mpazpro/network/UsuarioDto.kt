package com.duoc.mpazpro.network

data class UsuarioDto(
    val idUsuario: Long? = null,
    val nombre: String,
    val correo: String,
    val contrasena: String = "",
    val rol: String
)
