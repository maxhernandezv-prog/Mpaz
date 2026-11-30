package com.duoc.mpazpro.ui.screens

import com.duoc.mpazpro.AsignaturaEducativa
import com.duoc.mpazpro.ui.components.ConstructorCuestionarioAlternativas
import com.duoc.mpazpro.ui.components.ConversorPreguntasJson
import com.duoc.mpazpro.ui.components.PreguntaBorrador
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.duoc.mpazpro.network.RegistroProgresoDto
import com.duoc.mpazpro.network.RetrofitClient
import com.duoc.mpazpro.network.UnidadDto
import kotlinx.coroutines.Dispatchers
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
    val calificacionDao = remember(db) { db.calificacionUnidadDao() }

    val scope = rememberCoroutineScope()

    val asignaturasGuardadas by asignaturaDao
        .obtenerTodas()
        .collectAsState(initial = emptyList())

    val calificacionesLocales by calificacionDao
        .obtenerTodas()
        .collectAsState(initial = emptyList())

    var calificacionesRemotas by remember {
        mutableStateOf<List<RegistroProgresoDto>>(emptyList())
    }

    val configuraciones = remember { mutableStateMapOf<String, ConfiguracionDocente>() }
    val revisionesUtp = remember { mutableStateMapOf<String, RevisionUtp>() }

    var cargando by remember { mutableStateOf(true) }
    var aviso by remember { mutableStateOf("") }

    var actividadAEliminar by remember { mutableStateOf<Pair<String, Unidad>?>(null) }

    val nombresAsignaturasDisponibles = remember(asignaturas, asignaturasGuardadas) {
        val setNombres = linkedSetOf<String>()
        asignaturasGuardadas.forEach { setNombres.add(it.nombre) }
        asignaturas.forEach { setNombres.add(it.nombre) }
        if (setNombres.isEmpty()) {
            setNombres.add("General")
        }
        setNombres.toList()
    }

    var mostrarFormularioActividad by remember { mutableStateOf(false) }
    var nombreAsignaturaDestino by remember { mutableStateOf("") }
    var tituloNuevaActividad by remember { mutableStateOf("") }
    var descripcionNuevaActividad by remember { mutableStateOf("") }
    var contenidoNuevaActividad by remember { mutableStateOf("") }
    val preguntasBorrador = remember { mutableStateListOf(PreguntaBorrador()) }

    LaunchedEffect(configuracionDao, revisionDao) {
        try {
            withContext(Dispatchers.IO) {
                configuracionDao.obtenerTodas().forEach { configuracion ->
                    configuraciones[configuracion.clave] = configuracion
                }
                revisionDao.obtenerTodas().forEach { revision ->
                    revisionesUtp[revision.clave] = revision
                }
                try {
                    val resp = RetrofitClient.apiService.getProgreso()
                    if (resp.isSuccessful) {
                        calificacionesRemotas = resp.body().orEmpty()
                    }
                } catch (_: Exception) {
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

    fun actualizarLimiteIntentos(
        clave: String,
        configActual: ConfiguracionDocente,
        tituloActividad: String,
        nuevoLimite: Int
    ) {
        val ajustado = nuevoLimite.coerceIn(1, 10)
        val nuevaCfg = configActual.copy(limiteIntentos = ajustado)
        configuraciones[clave] = nuevaCfg
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    configuracionDao.guardar(nuevaCfg)
                }
                aviso = "Intentos actualizados a $ajustado en '$tituloActividad'."
            } catch (_: Exception) {
                aviso = "No se pudo actualizar el límite de intentos."
            }
        }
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
                    "Actividad publicada para los estudiantes: $titulo"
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
            text = "Crea nuevas actividades con preguntas de alternativas y publica el material autorizado.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = {
                nombreAsignaturaDestino = nombresAsignaturasDisponibles.first()
                tituloNuevaActividad = ""
                descripcionNuevaActividad = ""
                contenidoNuevaActividad = ""
                preguntasBorrador.clear()
                preguntasBorrador.add(PreguntaBorrador())
                mostrarFormularioActividad = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("＋ Crear nueva actividad")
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
        // SECCIÓN 1: MATERIAL INICIAL AUTORIZADO POR UTP
        // =========================================================
        Text(
            text = "Material inicial autorizado por UTP",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Solo aparecen las actividades aprobadas por UTP. Puedes configurar intentos, publicarlas o retirarlas.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val asignaturasAutorizadas = asignaturas.map { asignatura ->
            val actividadesAutorizadas = asignatura.unidades.filter { unidad ->
                val clave = "${asignatura.nombre}::${unidad.titulo}"
                val estado = revisionesUtp[clave]?.estado ?: "En revisión"
                estado == "Autorizado" || estado == "Publicado"
            }
            asignatura.nombre to actividadesAutorizadas
        }.filter { it.second.isNotEmpty() }

        if (asignaturasAutorizadas.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = "Aún no hay actividades del material inicial autorizadas por UTP.",
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            asignaturasAutorizadas.forEach { (nombreAsignatura, actividades) ->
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
                                    text = "${actividades.size} actividad(es) autorizada(s)",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            TextButton(onClick = { desplegado = !desplegado }) {
                                Text(if (desplegado) "▲ Ocultar" else "▼ Ver actividades")
                            }
                        }

                        if (desplegado) {
                            Spacer(Modifier.height(8.dp))

                            actividades.forEach { actividad ->
                                val clave = "$nombreAsignatura::${actividad.titulo}"
                                val config = obtenerConfiguracion(
                                    clave = clave,
                                    asignatura = nombreAsignatura,
                                    titulo = actividad.titulo
                                )
                                val revision = obtenerRevision(clave, nombreAsignatura, actividad.titulo)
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
                                            text = actividad.titulo,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                        Text(actividad.descripcion, fontSize = 13.sp)
                                        Spacer(Modifier.height(4.dp))
                                        Text("Preguntas: ${actividad.preguntas.size}", fontSize = 12.sp)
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
                                        HorizontalDivider()
                                        Spacer(Modifier.height(8.dp))

                                        SelectorLimiteIntentos(
                                            limiteActual = config.limiteIntentos,
                                            onDisminuir = {
                                                actualizarLimiteIntentos(
                                                    clave = clave,
                                                    configActual = config,
                                                    tituloActividad = actividad.titulo,
                                                    nuevoLimite = config.limiteIntentos - 1
                                                )
                                            },
                                            onAumentar = {
                                                actualizarLimiteIntentos(
                                                    clave = clave,
                                                    configActual = config,
                                                    tituloActividad = actividad.titulo,
                                                    nuevoLimite = config.limiteIntentos + 1
                                                )
                                            }
                                        )

                                        Spacer(Modifier.height(8.dp))

                                        if (esPublicado) {
                                            OutlinedButton(
                                                onClick = {
                                                    cambiarEstadoPublicacion(
                                                        clave = clave,
                                                        asignatura = nombreAsignatura,
                                                        titulo = actividad.titulo,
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
                                                        titulo = actividad.titulo,
                                                        nuevoEstado = "Publicado",
                                                        detalleHistorial = "Actividad publicada por docente"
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
        // SECCIÓN 2: ACTIVIDADES CREADAS Y EN REVISIÓN
        // =========================================================
        Text(
            text = "Actividades creadas y en revisión",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Despliega cada asignatura para gestionar publicación, límite de intentos o eliminar actividades.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (asignaturasGuardadas.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = "Aún no hay actividades creadas. Usa el botón '＋ Crear nueva actividad' de arriba.",
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            asignaturasGuardadas.forEach { asignatura ->
                val actividadesAsig by unidadDao
                    .obtenerPorAsignatura(asignatura.idAsignatura)
                    .collectAsState(initial = emptyList())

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
                                    text = asignatura.nombre,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${actividadesAsig.size} actividad(es) creada(s)",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            TextButton(onClick = { desplegado = !desplegado }) {
                                Text(if (desplegado) "▲ Ocultar" else "▼ Ver actividades")
                            }
                        }

                        if (desplegado) {
                            Spacer(Modifier.height(8.dp))

                            if (actividadesAsig.isEmpty()) {
                                Text(
                                    text = "Esta asignatura todavía no tiene actividades registradas.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }

                            actividadesAsig.forEach { unidad ->
                                val clave = "${asignatura.nombre}::${unidad.titulo}"
                                val config = obtenerConfiguracion(
                                    clave = clave,
                                    asignatura = asignatura.nombre,
                                    titulo = unidad.titulo
                                )
                                val revision = obtenerRevision(
                                    clave = clave,
                                    asignatura = asignatura.nombre,
                                    titulo = unidad.titulo
                                )
                                val estaAutorizada = revision.estado == "Autorizado" || revision.estado == "Publicado"
                                val estaPublicada = revision.estado == "Publicado"
                                val cantidadPreguntas = ConversorPreguntasJson.desdeJson(unidad.preguntasJson).size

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

                                        if (unidad.descripcion.isNotBlank()) {
                                            Text(unidad.descripcion, fontSize = 13.sp)
                                        }

                                        Spacer(Modifier.height(4.dp))

                                        Text("Preguntas: $cantidadPreguntas", fontSize = 12.sp)

                                        Text(
                                            text = "Estado: ${revision.estado}",
                                            fontWeight = FontWeight.Bold,
                                            color = if (estaAutorizada) {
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
                                        HorizontalDivider()
                                        Spacer(Modifier.height(8.dp))

                                        SelectorLimiteIntentos(
                                            limiteActual = config.limiteIntentos,
                                            onDisminuir = {
                                                actualizarLimiteIntentos(
                                                    clave = clave,
                                                    configActual = config,
                                                    tituloActividad = unidad.titulo,
                                                    nuevoLimite = config.limiteIntentos - 1
                                                )
                                            },
                                            onAumentar = {
                                                actualizarLimiteIntentos(
                                                    clave = clave,
                                                    configActual = config,
                                                    tituloActividad = unidad.titulo,
                                                    nuevoLimite = config.limiteIntentos + 1
                                                )
                                            }
                                        )

                                        Spacer(Modifier.height(8.dp))

                                        if (estaAutorizada) {
                                            if (estaPublicada) {
                                                OutlinedButton(
                                                    onClick = {
                                                        cambiarEstadoPublicacion(
                                                            clave = clave,
                                                            asignatura = asignatura.nombre,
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
                                                            asignatura = asignatura.nombre,
                                                            titulo = unidad.titulo,
                                                            nuevoEstado = "Publicado",
                                                            detalleHistorial = "Actividad publicada por docente"
                                                        )
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Publicar para estudiantes")
                                                }
                                            }
                                            Spacer(Modifier.height(6.dp))
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                actividadAEliminar = asignatura.nombre to unidad
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Eliminar actividad",
                                                color = MaterialTheme.colorScheme.error
                                            )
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
        // SECCIÓN 3: RESULTADOS Y CALIFICACIONES DE ESTUDIANTES
        // =========================================================
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Calificaciones de Estudiantes",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            TextButton(
                onClick = {
                    scope.launch {
                        try {
                            val resp = withContext(Dispatchers.IO) {
                                RetrofitClient.apiService.getProgreso()
                            }
                            if (resp.isSuccessful) {
                                calificacionesRemotas = resp.body().orEmpty()
                                aviso = "Calificaciones actualizadas desde el servidor."
                            }
                        } catch (_: Exception) {
                            aviso = "Mostrando calificaciones locales."
                        }
                    }
                }
            ) {
                Text("↻ Actualizar")
            }
        }

        val listaMostrar = if (calificacionesRemotas.isNotEmpty()) {
            calificacionesRemotas
        } else {
            calificacionesLocales.map {
                RegistroProgresoDto(
                    idRegistro = it.idRegistro,
                    estudianteNombre = it.estudianteNombre,
                    asignatura = it.asignatura,
                    unidadTitulo = it.unidadTitulo,
                    correctas = it.correctas,
                    totalPreguntas = it.totalPreguntas,
                    nota = it.nota,
                    aprobado = it.aprobado,
                    fecha = it.fecha
                )
            }
        }

        if (listaMostrar.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = "Aún no hay evaluaciones completadas por estudiantes.",
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
            }
        } else {
            listaMostrar.forEach { reg ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${reg.asignatura} — ${reg.unidadTitulo}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "Estudiante: ${reg.estudianteNombre} • ${reg.fecha}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Aciertos: ${reg.correctas}/${reg.totalPreguntas} (${if (reg.aprobado) "Aprobado" else "Reprobado"})",
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "%.1f", reg.nota),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (reg.aprobado) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                }
            }
        }
    }

    // =========================================================
    // DIÁLOGO: CONFIRMAR ELIMINACIÓN DE ACTIVIDAD
    // =========================================================
    val pendienteEliminar = actividadAEliminar
    if (pendienteEliminar != null) {
        val (nombreAsigEliminar, unidadEliminar) = pendienteEliminar
        AlertDialog(
            onDismissRequest = { actividadAEliminar = null },
            title = { Text("Eliminar actividad") },
            text = {
                Text("¿Seguro que deseas eliminar la actividad '${unidadEliminar.titulo}' de $nombreAsigEliminar?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    unidadDao.eliminar(unidadEliminar)
                                }
                                val clave = "$nombreAsigEliminar::${unidadEliminar.titulo}"
                                revisionesUtp.remove(clave)
                                configuraciones.remove(clave)
                                aviso = "Actividad '${unidadEliminar.titulo}' eliminada."
                            } catch (_: Exception) {
                                aviso = "No se pudo eliminar la actividad."
                            } finally {
                                actividadAEliminar = null
                            }
                        }
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { actividadAEliminar = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // =========================================================
    // DIÁLOGO: CREAR ACTIVIDAD CON CUESTIONARIO DE ALTERNATIVAS
    // =========================================================
    if (mostrarFormularioActividad) {
        val hayPreguntasValidas = preguntasBorrador.any { p ->
            p.enunciado.isNotBlank() && p.opciones.count { it.isNotBlank() } >= 2
        }

        AlertDialog(
            onDismissRequest = { mostrarFormularioActividad = false },
            title = { Text("Nueva actividad") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Selecciona la asignatura:",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        nombresAsignaturasDisponibles.forEach { nombreAsig ->
                            FilterChip(
                                selected = nombreAsignaturaDestino == nombreAsig,
                                onClick = { nombreAsignaturaDestino = nombreAsig },
                                label = { Text(nombreAsig) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    OutlinedTextField(
                        value = tituloNuevaActividad,
                        onValueChange = { tituloNuevaActividad = it },
                        label = { Text("Título de la actividad *") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = descripcionNuevaActividad,
                        onValueChange = { descripcionNuevaActividad = it },
                        label = { Text("Descripción breve") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = contenidoNuevaActividad,
                        onValueChange = { contenidoNuevaActividad = it },
                        label = { Text("Contenido educativo") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )

                    HorizontalDivider()

                    ConstructorCuestionarioAlternativas(preguntas = preguntasBorrador)
                }
            },
            confirmButton = {
                Button(
                    enabled = tituloNuevaActividad.isNotBlank() && hayPreguntasValidas,
                    onClick = {
                        val tituloLimpio = tituloNuevaActividad.trim()
                        val descLimpia = descripcionNuevaActividad.trim()
                        val contLimpio = contenidoNuevaActividad.trim()
                        val asigNombre = nombreAsignaturaDestino.ifBlank { "General" }
                        val jsonPreguntas = ConversorPreguntasJson.aJson(preguntasBorrador)

                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    val asigEntity = asignaturaDao.obtenerPorNombre(asigNombre)
                                    val idAsig = if (asigEntity != null) {
                                        asigEntity.idAsignatura
                                    } else {
                                        val descBase = asignaturas.firstOrNull {
                                            it.nombre.equals(asigNombre, ignoreCase = true)
                                        }?.descripcion.orEmpty()
                                        asignaturaDao.insertar(
                                            Asignatura(
                                                nombre = asigNombre,
                                                descripcion = descBase,
                                                publicada = true
                                            )
                                        )
                                    }

                                    unidadDao.insertar(
                                        Unidad(
                                            idAsignatura = idAsig,
                                            titulo = tituloLimpio,
                                            descripcion = descLimpia,
                                            contenido = contLimpio,
                                            preguntasJson = jsonPreguntas,
                                            publicada = false
                                        )
                                    )

                                    val clave = "$asigNombre::$tituloLimpio"
                                    val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                                        .format(Date())
                                    val rev = RevisionUtp(
                                        clave = clave,
                                        asignatura = asigNombre,
                                        unidadTitulo = tituloLimpio,
                                        estado = "En revisión",
                                        observacion = "",
                                        historial = "$fecha — Actividad creada por docente con cuestionario"
                                    )
                                    revisionDao.guardar(rev)
                                    revisionesUtp[clave] = rev

                                    try {
                                        RetrofitClient.apiService.crearUnidad(
                                            UnidadDto(
                                                idAsignatura = idAsig,
                                                asignaturaNombre = asigNombre,
                                                titulo = tituloLimpio,
                                                descripcion = descLimpia,
                                                contenido = contLimpio,
                                                preguntasJson = jsonPreguntas,
                                                estado = "En revisión"
                                            )
                                        )
                                    } catch (_: Exception) {
                                    }
                                }
                                aviso = "Actividad '$tituloLimpio' creada y enviada a revisión UTP."
                                mostrarFormularioActividad = false
                            } catch (_: Exception) {
                                aviso = "No se pudo guardar la actividad."
                            }
                        }
                    }
                ) {
                    Text("Guardar actividad")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarFormularioActividad = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun SelectorLimiteIntentos(
    limiteActual: Int,
    onDisminuir: () -> Unit,
    onAumentar: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Límite de intentos: $limiteActual",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onDisminuir,
                enabled = limiteActual > 1
            ) {
                Text("−")
            }

            OutlinedButton(
                onClick = onAumentar,
                enabled = limiteActual < 10
            ) {
                Text("+")
            }
        }
    }
}