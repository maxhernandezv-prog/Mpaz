package com.duoc.mpazpro.network

import retrofit2.Response
import retrofit2.http.*

interface ApiService {

    // 1. Autenticación (3 roles: Estudiante, Docente, UTP)
    @POST("api/auth/registro")
    suspend fun registrar(
        @Body request: UsuarioDto
    ): Response<AuthResponse>

    @POST("api/auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<AuthResponse>

    // 2. Asignaturas
    @GET("api/asignaturas")
    suspend fun getAsignaturas(): Response<List<AsignaturaDto>>

    @POST("api/asignaturas")
    suspend fun crearAsignatura(
        @Body request: AsignaturaDto
    ): Response<AsignaturaDto>

    // 3. Unidades y flujo UTP -> Docente -> Estudiante
    @GET("api/unidades")
    suspend fun getUnidades(
        @Query("estado") estado: String? = null
    ): Response<List<UnidadDto>>

    @POST("api/unidades")
    suspend fun crearUnidad(
        @Body request: UnidadDto
    ): Response<UnidadDto>

    @PUT("api/unidades/{id}/estado")
    suspend fun actualizarEstadoUnidad(
        @Path("id") id: Long,
        @Body body: Map<String, String>
    ): Response<UnidadDto>

    // 4. Registro de progreso y calificaciones
    @GET("api/progreso")
    suspend fun getProgreso(): Response<List<RegistroProgresoDto>>

    @POST("api/progreso")
    suspend fun guardarProgreso(
        @Body request: RegistroProgresoDto
    ): Response<RegistroProgresoDto>
}