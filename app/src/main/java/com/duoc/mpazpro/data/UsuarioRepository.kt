package com.duoc.mpazpro.data

import com.duoc.mpazpro.network.LoginRequest
import com.duoc.mpazpro.network.RetrofitClient
import com.duoc.mpazpro.network.UsuarioDto
import java.security.MessageDigest

data class ResultadoAuth(
    val exito: Boolean,
    val mensaje: String,
    val usuario: Usuario? = null
)

class UsuarioRepository(private val usuarioDao: UsuarioDao) {

    // Función auxiliar para mantener el hash consistente en Room
    private fun generarHash(texto: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(texto.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun registrar(
        nombre: String,
        correo: String,
        contrasena: String,
        rol: String
    ): ResultadoAuth {
        if (nombre.isBlank() || correo.isBlank() || contrasena.length < 8) {
            return ResultadoAuth(false, "Completa todos los campos (contraseña mínimo 8 caracteres).")
        }

        val hashLocal = generarHash(contrasena)

        // 1. Intentar registrar en Spring Boot
        try {
            val dto = UsuarioDto(nombre = nombre, correo = correo, contrasena = contrasena, rol = rol)
            val response = RetrofitClient.apiService.registrar(dto)
            if (response.isSuccessful && response.body()?.exito == true) {
                val usuarioLocal = Usuario(
                    nombre = nombre,
                    correo = correo,
                    contrasenaHash = hashLocal,
                    rol = rol
                )
                if (usuarioDao.buscarPorCorreo(correo) == null) {
                    usuarioDao.insertar(usuarioLocal)
                }
                return ResultadoAuth(true, response.body()?.mensaje ?: "Cuenta creada correctamente.", usuarioLocal)
            } else if (response.code() == 400) {
                return ResultadoAuth(false, "El correo ya está registrado en el servidor.")
            }
        } catch (_: Exception) {
            // Si el servidor no responde, continuamos con registro local Room
        }

        // 2. Respaldo local Room
        val existente = usuarioDao.buscarPorCorreo(correo)
        if (existente != null) {
            return ResultadoAuth(false, "Este correo ya está registrado.")
        }
        val nuevo = Usuario(
            nombre = nombre,
            correo = correo,
            contrasenaHash = hashLocal,
            rol = rol
        )
        usuarioDao.insertar(nuevo)
        return ResultadoAuth(true, "Cuenta creada correctamente (modo local).", nuevo)
    }

    suspend fun iniciarSesion(correo: String, contrasena: String): ResultadoAuth {
        if (correo.isBlank() || contrasena.isBlank()) {
            return ResultadoAuth(false, "Ingresa correo y contraseña.")
        }

        val hashIngresado = generarHash(contrasena)

        // 1. Intentar autenticar contra Spring Boot
        try {
            val response = RetrofitClient.apiService.login(LoginRequest(correo, contrasena))
            if (response.isSuccessful && response.body()?.exito == true) {
                val uRemoto = response.body()?.usuario
                if (uRemoto != null) {
                    val usuarioLocal = Usuario(
                        nombre = uRemoto.nombre,
                        correo = uRemoto.correo,
                        contrasenaHash = hashIngresado,
                        rol = uRemoto.rol
                    )
                    if (usuarioDao.buscarPorCorreo(correo) == null) {
                        usuarioDao.insertar(usuarioLocal)
                    }
                    return ResultadoAuth(true, "Bienvenido, ${usuarioLocal.nombre}", usuarioLocal)
                }
            } else if (response.code() == 401) {
                return ResultadoAuth(false, "Correo o contraseña incorrectos.")
            }
        } catch (_: Exception) {
            // Si el servidor está apagado, validar contra Room local
        }

        // 2. Respaldo local Room (comparando contra contrasenaHash)
        val local = usuarioDao.buscarPorCorreo(correo)
        return if (local != null && (local.contrasenaHash == hashIngresado || local.contrasenaHash == contrasena)) {
            ResultadoAuth(true, "Bienvenido, ${local.nombre}", local)
        } else {
            ResultadoAuth(false, "Correo o contraseña incorrectos.")
        }
    }
}