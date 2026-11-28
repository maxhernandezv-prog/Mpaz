package com.duoc.mpazpro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duoc.mpazpro.data.Asignatura
import com.duoc.mpazpro.data.ConfiguracionDocente
import com.duoc.mpazpro.data.MpazDatabase
import com.duoc.mpazpro.data.RevisionUtp
import com.duoc.mpazpro.data.Unidad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PantallaDocente(
    asignaturas: List<AsignaturaEducativa> = emptyList()
) {
    val context = LocalContext.current

    val db = remember(context) {
        MpazDatabase.obtenerInstancia(context)
    }

    val asignaturaDao = remember(db) { db.asignaturaDao() }
    val unidadDao = remember(db) { db.unidadDao() }
    val configuracionDao = remember(db) { db.configuracionDocenteDao() }
    val revisionDao = remember(db) { db.revisionUtpDao() }

    val scope = rememberCoroutineScope()

    val asignaturasGuardadas by asignaturaDao
        .obtenerTodas()
        .collectAsState(initial = emptyList())

    var idAsignaturaSeleccionada by remember {
        mutableStateOf<Long?>(null)
    }

    val unidadesGuardadas by remember(idAsignaturaSeleccionada) {
        val idActual = idAsignaturaSeleccionada
        if (idActual == null) {
            flowOf(emptyList<Unidad>())
        } else {
            unidadDao.obtenerPorAsignatura(idActual)
        }
    }.collectAsState(initial = emptyList())

    val configuraciones = remember { mutableStateMapOf<String, ConfiguracionDocente>() }
    val revisionesUtp = remember { mutableStateMapOf<String, RevisionUtp>() }

    var cargando by remember { mutableStateOf(true) }
    var guardando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf("") }

    // Lista unificada de nombres de asignaturas disponibles para crear unidades
    val nombresAsignaturasDisponibles = remember(asignaturas, asignaturasGuardadas) {
        val setNombres = linkedSetOf<String>()
        asignaturasGuardadas.forEach { setNombres.add(it.nombre) }
        asignaturas.forEach { setNombres.add(it.nombre) }
        if (setNombres.isEmpty()) {
            setNombres.add("General")
        }
        setNombres.toList()
    }

    // Estados para el formulario de creación de unidad (siempre disponible)
    var mostrarFormularioUnidad by remember { mutableStateOf(false) }
    var nombreAsignaturaDestino by remember { mutableStateOf("") }
    var tituloNuevaUnidad by remember { mutableStateOf("") }
    var descripcionNuevaUnidad by remember { mutableStateOf("") }
    var contenidoNuevaUnidad by remember { mutableStateOf("") }

    LaunchedEffect(asignaturasGuardadas) {
        if (idAsignaturaSeleccionada == null && asignaturasGuardadas.isNotEmpty()) {
            idAsignaturaSeleccionada = asignaturasGuardadas.first().idAsignatura
        }
        if (
            idAsignaturaSeleccionada != null &&
            asignaturasGuardadas.none { it.idAsignatura == idAsignaturaSeleccionada }
        ) {
            idAsignaturaSeleccionada = asignaturasGuardadas.firstOrNull()?.idAsignatura
        }
    }

    LaunchedEffect(configuracionDao, revisionDao) {
        try {
            withContext(Dispatchers.IO) {
                configuracionDao.obtenerTodas().forEach { configuracion ->
                    configuraciones[configuracion.clave] = configuracion
                }
                revisionDao.obtenerTodas().forEach { revision ->
                    revisionesUtp[revision.clave] = revision
                }
            }
        } catch (_: Exception) {
            aviso = "No se pudieron cargar los datos guardados."
        } finally {
            cargando = false
        }
    }

    fun obtenerConfiguracion(
        clave: String,
        asignatura: String,
        titulo: String
    ): ConfiguracionDocente {
        return configuraciones[clave]
            ?: ConfiguracionDocente(
                clave = clave,
                asignatura = asignatura,
                unidadTitulo = titulo
            )
    }

    fun obtenerRevision(
        clave: String,
        asignatura: String,
        titulo: String
    ): RevisionUtp {
        return revisionesUtp[clave] ?: RevisionUtp(
            clave = clave,
            asignatura = asignatura,
            unidadTitulo = titulo,
            estado = "En revisión"
        )
    }

    fun cambiarEstadoPublicacion(
        clave: String,
        asignatura: String,
        titulo: String,
        nuevoEstado: String,
        detalleHistorial: String
    ) {
        val actual = obtenerRevision(clave, asignatura, titulo)
        val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val entrada = "$fecha — $detalleHistorial"
        val historial = if (actual.historial.isBlank()) entrada else "${actual.historial}\n$entrada"

        val actualizada = actual.copy(
            estado = nuevoEstado,
            historial = historial
        )
        revisionesUtp[clave] = actualizada

        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    revisionDao.guardar(actualizada)
                }
                aviso = if (nuevoEstado == "Publicado") {
                    "Material publicado para los estudiantes: $titulo"
                } else {
                    "Publicación retirada: $titulo"
                }
            } catch (_: Exception) {
                aviso = "No se pudo actualizar el estado de publicación."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Panel Docente",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Crea nuevas unidades para revisión UTP, configura actividades y publica el material autorizado.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Botón principal SIEMPRE VISIBLE para que el docente cree unidades
        Button(
            onClick = {
                val asigActiva = asignaturasGuardadas.firstOrNull {
                    it.idAsignatura == idAsignaturaSeleccionada
                }?.nombre
                nombreAsignaturaDestino = asigActiva ?: nombresAsignaturasDisponibles.first()
                tituloNuevaUnidad = ""
                descripcionNuevaUnidad = ""
                contenidoNuevaUnidad = ""
                mostrarFormularioUnidad = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("＋ Crear nueva unidad (enviar a revisión UTP)")
        }

        if (cargando) {
            CircularProgressIndicator()
            Text("Cargando datos…")
        }

        if (aviso.isNotBlank()) {
            Text(
                text = aviso,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }

        // =========================================================
        // SECCIÓN 1: MATERIAL INICIAL AUTORIZADO POR UTP (COMPRIMIDO)
        // =========================================================
        Text(
            text = "Material inicial autorizado por UTP",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Solo aparecen las unidades aprobadas por UTP. Puedes publicarlas o retirarlas.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val asignaturasAutorizadas = asignaturas.map { asignatura ->
            val unidadesAutorizadas = asignatura.unidades.filter { unidad ->
                val clave = "${asignatura.nombre}::${unidad.titulo}"
                val estado = revisionesUtp[clave]?.estado ?: "En revisión"
                estado == "Autorizado" || estado == "Publicado"
            }
            asignatura.nombre to unidadesAutorizadas
        }.filter { it.second.isNotEmpty() }

        if (asignaturasAutorizadas.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = "Aún no hay unidades del material inicial autorizadas por UTP.",
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            asignaturasAutorizadas.forEach { (nombreAsignatura, unidades) ->
                var desplegado by remember { mutableStateOf(false) }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = nombreAsignatura,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${unidades.size} unidad(es) autorizada(s)",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            TextButton(onClick = { desplegado = !desplegado }) {
                                Text(if (desplegado) "▲ Ocultar" else "▼ Ver unidades")
                            }
                        }

                        if (desplegado) {
                            Spacer(Modifier.height(8.dp))

                            unidades.forEach { unidad ->
                                val clave = "$nombreAsignatura::${unidad.titulo}"
                                val revision = obtenerRevision(clave, nombreAsignatura, unidad.titulo)
                                val esPublicado = revision.estado == "Publicado"

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    )
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(
                                            text = unidad.titulo,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                        Text(unidad.descripcion, fontSize = 13.sp)
                                        Spacer(Modifier.height(4.dp))
                                        Text("Preguntas: ${unidad.preguntas.size}", fontSize = 12.sp)
                                        Text(
                                            text = "Estado: ${revision.estado}",
                                            fontWeight = FontWeight.Bold,
                                            color = if (esPublicado) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.secondary
                                            }
                                        )

                                        if (revision.observacion.isNotBlank()) {
                                            Text(
                                                text = "Observación UTP: ${revision.observacion}",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }

                                        Spacer(Modifier.height(8.dp))

                                        if (esPublicado) {
                                            OutlinedButton(
                                                onClick = {
                                                    cambiarEstadoPublicacion(
                                                        clave = clave,
                                                        asignatura = nombreAsignatura,
                                                        titulo = unidad.titulo,
                                                        nuevoEstado = "Autorizado",
                                                        detalleHistorial = "Publicación retirada por docente"
                                                    )
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("Retirar publicación")
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    cambiarEstadoPublicacion(
                                                        clave = clave,
                                                        asignatura = nombreAsignatura,
                                                        titulo = unidad.titulo,
                                                        nuevoEstado = "Publicado",
                                                        detalleHistorial = "Contenido publicado por docente"
                                                    )
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("Publicar para estudiantes")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))

        // =========================================================
        // SECCIÓN 2: ASIGNATURAS Y UNIDADES CREADAS (BASE DE DATOS)
        // =========================================================
        Text(
            text = "Unidades creadas y en revisión",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Selecciona una asignatura para revisar el estado de sus unidades o publicar las ya autorizadas por UTP.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (asignaturasGuardadas.isEmpty()) {
            Text(
                text = "Aún no hay unidades creadas. Usa el botón '＋ Crear nueva unidad' de arriba para enviar la primera a UTP.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                asignaturasGuardadas.forEach { asignatura ->
                    FilterChip(
                        selected = idAsignaturaSeleccionada == asignatura.idAsignatura,
                        onClick = {
                            idAsignaturaSeleccionada = asignatura.idAsignatura
                            aviso = ""
                        },
                        label = { Text(asignatura.nombre) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        val asignaturaSeleccionada = asignaturasGuardadas.firstOrNull {
            it.idAsignatura == idAsignaturaSeleccionada
        }

        if (asignaturaSeleccionada != null) {
            Text(
                text = asignaturaSeleccionada.nombre,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            if (asignaturaSeleccionada.descripcion.isNotBlank()) {
                Text(asignaturaSeleccionada.descripcion)
            }

            if (unidadesGuardadas.isEmpty()) {
                Text(
                    text = "Esta asignatura todavía no tiene unidades creadas.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            unidadesGuardadas.forEach { unidad ->
                val clave = "${asignaturaSeleccionada.nombre}::${unidad.titulo}"
                val config = obtenerConfiguracion(
                    clave = clave,
                    asignatura = asignaturaSeleccionada.nombre,
                    titulo = unidad.titulo
                )
                val revision = obtenerRevision(
                    clave = clave,
                    asignatura = asignaturaSeleccionada.nombre,
                    titulo = unidad.titulo
                )
                val estaAutorizada = revision.estado == "Autorizado" || revision.estado == "Publicado"
                val estaPublicada = revision.estado == "Publicado"

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = unidad.titulo,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "Estado UTP: ${revision.estado}",
                            fontWeight = FontWeight.Bold,
                            color = if (estaAutorizada) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )

                        if (revision.observacion.isNotBlank()) {
                            Text(
                                text = "Observación UTP: ${revision.observacion}",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (unidad.descripcion.isNotBlank()) {
                            Text(unidad.descripcion)
                        }

                        if (unidad.contenido.isNotBlank()) {
                            Text(
                                text = "Contenido:",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(unidad.contenido)
                        }

                        if (!estaAutorizada) {
                            Text(
                                text = "Pendiente de autorización por UTP para poder publicarse.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (estaPublicada) {
                            OutlinedButton(
                                onClick = {
                                    cambiarEstadoPublicacion(
                                        clave = clave,
                                        asignatura = asignaturaSeleccionada.nombre,
                                        titulo = unidad.titulo,
                                        nuevoEstado = "Autorizado",
                                        detalleHistorial = "Publicación retirada por docente"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Retirar publicación")
                            }
                        } else {
                            Button(
                                onClick = {
                                    cambiarEstadoPublicacion(
                                        clave = clave,
                                        asignatura = asignaturaSeleccionada.nombre,
                                        titulo = unidad.titulo,
                                        nuevoEstado = "Publicado",
                                        detalleHistorial = "Unidad publicada por docente"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Publicar para estudiantes")
                            }
                        }

                        HorizontalDivider()

                        Text(
                            text = "Parámetros pedagógicos",
                            fontWeight = FontWeight.SemiBold
                        )

                        OutlinedTextField(
                            value = config.objetivosAprendizaje,
                            onValueChange = { nuevoValor ->
                                configuraciones[clave] = config.copy(
                                    objetivosAprendizaje = nuevoValor
                                )
                            },
                            label = { Text("Objetivos de Aprendizaje (OA)") },
                            placeholder = { Text("Ej.: OA 2, OA 4") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = config.tipoActividad,
                            onValueChange = { nuevoValor ->
                                configuraciones[clave] = config.copy(
                                    tipoActividad = nuevoValor
                                )
                            },
                            label = { Text("Tipo de actividad") },
                            placeholder = { Text("Desafío, práctica, cuestionario…") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = config.instrucciones,
                            onValueChange = { nuevoValor ->
                                configuraciones[clave] = config.copy(
                                    instrucciones = nuevoValor
                                )
                            },
                            label = { Text("Instrucciones para la actividad") },
                            placeholder = { Text("Escribe las instrucciones...") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Límite de intentos")
                            Text("${config.limiteIntentos}")
                        }

                        Slider(
                            value = config.limiteIntentos.toFloat(),
                            onValueChange = { nuevoValor ->
                                configuraciones[clave] = config.copy(
                                    limiteIntentos = nuevoValor.toInt().coerceIn(1, 10)
                                )
                            },
                            valueRange = 1f..10f,
                            steps = 8
                        )

                        OutlinedButton(
                            onClick = {
                                val actual = configuraciones[clave] ?: config
                                scope.launch {
                                    guardando = true
                                    try {
                                        withContext(Dispatchers.IO) {
                                            configuracionDao.guardar(actual)
                                        }
                                        aviso = "Configuración guardada: ${unidad.titulo}"
                                    } catch (_: Exception) {
                                        aviso = "No se pudo guardar la configuración de ${unidad.titulo}."
                                    } finally {
                                        guardando = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !guardando
                        ) {
                            Text(if (guardando) "Guardando..." else "Guardar parámetros")
                        }
                    }
                }
            }
        }
    }

    // Diálogo para que el docente cree una unidad en cualquier materia (queda En revisión para UTP)
    if (mostrarFormularioUnidad) {
        AlertDialog(
            onDismissRequest = { mostrarFormularioUnidad = false },
            title = { Text("Nueva unidad para revisión UTP") },
            text = {
                Column(
                    modifier = Modifier
                        .height(380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "1. Selecciona la asignatura:",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )

                    nombresAsignaturasDisponibles.forEach { nombreOpcion ->
                        FilterChip(
                            selected = nombreAsignaturaDestino == nombreOpcion,
                            onClick = { nombreAsignaturaDestino = nombreOpcion },
                            label = { Text(nombreOpcion) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = tituloNuevaUnidad,
                        onValueChange = { tituloNuevaUnidad = it },
                        label = { Text("Título de la unidad") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = descripcionNuevaUnidad,
                        onValueChange = { descripcionNuevaUnidad = it },
                        label = { Text("Descripción") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = contenidoNuevaUnidad,
                        onValueChange = { contenidoNuevaUnidad = it },
                        label = { Text("Contenido educativo") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    Text(
                        text = "Esta unidad se enviará en estado 'En revisión'. Podrás publicarla cuando UTP la autorice.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = tituloNuevaUnidad.isNotBlank() && nombreAsignaturaDestino.isNotBlank() && !guardando,
                    onClick = {
                        val tituloLimpio = tituloNuevaUnidad.trim()
                        val asigNombreLimpio = nombreAsignaturaDestino.trim()
                        val clave = "$asigNombreLimpio::$tituloLimpio"
                        val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

                        scope.launch {
                            guardando = true
                            try {
                                val idAsigFinal = withContext(Dispatchers.IO) {
                                    val existente = asignaturasGuardadas.firstOrNull {
                                        it.nombre.equals(asigNombreLimpio, ignoreCase = true)
                                    }
                                    if (existente != null) {
                                        existente.idAsignatura
                                    } else {
                                        val descBase = asignaturas.firstOrNull {
                                            it.nombre.equals(asigNombreLimpio, ignoreCase = true)
                                        }?.descripcion ?: "Asignatura educativa"
                                        asignaturaDao.insertar(
                                            Asignatura(
                                                nombre = asigNombreLimpio,
                                                descripcion = descBase,
                                                publicada = false
                                            )
                                        )
                                    }
                                }

                                val nuevaUnidad = Unidad(
                                    idAsignatura = idAsigFinal,
                                    titulo = tituloLimpio,
                                    descripcion = descripcionNuevaUnidad.trim(),
                                    contenido = contenidoNuevaUnidad.trim(),
                                    publicada = false
                                )
                                val nuevaRevision = RevisionUtp(
                                    clave = clave,
                                    asignatura = asigNombreLimpio,
                                    unidadTitulo = tituloLimpio,
                                    estado = "En revisión",
                                    historial = "$fecha — Unidad creada por docente y enviada a revisión UTP"
                                )

                                withContext(Dispatchers.IO) {
                                    unidadDao.insertar(nuevaUnidad)
                                    revisionDao.guardar(nuevaRevision)
                                }

                                idAsignaturaSeleccionada = idAsigFinal
                                revisionesUtp[clave] = nuevaRevision
                                aviso = "Unidad '$tituloLimpio' enviada a UTP para su autorización."
                                mostrarFormularioUnidad = false
                            } catch (_: Exception) {
                                aviso = "No se pudo crear la unidad."
                            } finally {
                                guardando = false
                            }
                        }
                    }
                ) {
                    Text(if (guardando) "Enviando..." else "Enviar a UTP")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarFormularioUnidad = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}