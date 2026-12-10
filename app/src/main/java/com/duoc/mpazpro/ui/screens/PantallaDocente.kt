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

    var unidadAEliminar by remember { mutableStateOf<Pair<String, Unidad>?>(null) }

    val nombresAsignaturasDisponibles = remember(asignaturas, asignaturasGuardadas) {
        val setNombres = linkedSetOf<String>()
        asignaturasGuardadas.forEach { setNombres.add(it.nombre) }
        asignaturas.forEach { setNombres.add(it.nombre) }
        if (setNombres.isEmpty()) {
            setNombres.add("General")
        }
        setNombres.toList()
    }

    // Estados para crear unidad (Paso 1)
    var mostrarFormularioUnidad by remember { mutableStateOf(false) }
    var nombreAsignaturaDestino by remember { mutableStateOf("") }
    var tituloNuevaUnidad by remember { mutableStateOf("") }
    var descripcionNuevaUnidad by remember { mutableStateOf("") }

    // Estados para subir/editar CONTENIDO (Paso 2A)
    var unidadEditandoContenido by remember { mutableStateOf<Unidad?>(null) }
    var nombreAsignaturaContenido by remember { mutableStateOf("") }
    var contenidoEditado by remember { mutableStateOf("") }

    // Estados para subir/editar CUESTIONARIO (Paso 2B)
    var unidadEditandoCuestionario by remember { mutableStateOf<Unidad?>(null) }
    var nombreAsignaturaCuestionario by remember { mutableStateOf("") }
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
        tituloUnidad: String,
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
                aviso = "Intentos actualizados a $ajustado en '$tituloUnidad'."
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
                    "Unidad publicada para los estudiantes: $titulo"
                } else {
                    "Publicación retirada: $titulo"
                }
            } catch (_: Exception) {
                aviso = "No se pudo actualizar el estado de publicación."
            }
        }
    }

    fun abrirSubirContenido(unidad: Unidad, nombreAsig: String) {
        unidadEditandoContenido = unidad
        nombreAsignaturaContenido = nombreAsig
        contenidoEditado = unidad.contenido
    }

    fun abrirSubirCuestionario(unidad: Unidad, nombreAsig: String) {
        unidadEditandoCuestionario = unidad
        nombreAsignaturaCuestionario = nombreAsig
        preguntasBorrador.clear()
        val existentes = ConversorPreguntasJson.desdeJson(unidad.preguntasJson)
        if (existentes.isNotEmpty()) {
            existentes.forEach { p ->
                preguntasBorrador.add(
                    PreguntaBorrador(
                        enunciado = p.enunciado,
                        opciones = p.opciones,
                        indiceCorrecto = p.indiceCorrecto,
                        explicacion = p.explicacion
                    )
                )
            }
        } else {
            preguntasBorrador.add(PreguntaBorrador())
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
            text = "Crea unidades, sube su contenido y cuestionario por separado y publica el material autorizado por UTP.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = {
                nombreAsignaturaDestino = nombresAsignaturasDisponibles.first()
                tituloNuevaUnidad = ""
                descripcionNuevaUnidad = ""
                mostrarFormularioUnidad = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("＋ Crear nueva unidad")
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
            text = "Solo aparecen las unidades aprobadas por UTP. Puedes configurar intentos, publicarlas o retirarlas.",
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
            asignaturasAutorizadas.forEach { (nombreAsignatura, unidadesBase) ->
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
                                    text = "${unidadesBase.size} unidad(es) autorizada(s)",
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

                            unidadesBase.forEach { unidad ->
                                val clave = "$nombreAsignatura::${unidad.titulo}"
                                val config = obtenerConfiguracion(
                                    clave = clave,
                                    asignatura = nombreAsignatura,
                                    titulo = unidad.titulo
                                )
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
                                        HorizontalDivider()
                                        Spacer(Modifier.height(8.dp))

                                        SelectorLimiteIntentos(
                                            limiteActual = config.limiteIntentos,
                                            onDisminuir = {
                                                actualizarLimiteIntentos(
                                                    clave = clave,
                                                    configActual = config,
                                                    tituloUnidad = unidad.titulo,
                                                    nuevoLimite = config.limiteIntentos - 1
                                                )
                                            },
                                            onAumentar = {
                                                actualizarLimiteIntentos(
                                                    clave = clave,
                                                    configActual = config,
                                                    tituloUnidad = unidad.titulo,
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
                                                        detalleHistorial = "Unidad publicada por docente"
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
        // SECCIÓN 2: UNIDADES CREADAS Y EN REVISIÓN
        // =========================================================
        Text(
            text = "Unidades creadas y en revisión",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Despliega cada asignatura para subir contenido o cuestionario a una unidad, configurar intentos o publicarla.",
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
                    text = "Aún no hay unidades creadas. Usa el botón '＋ Crear nueva unidad' de arriba.",
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            asignaturasGuardadas.forEach { asignatura ->
                val unidadesAsig by unidadDao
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
                                    text = "${unidadesAsig.size} unidad(es) creada(s)",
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

                            if (unidadesAsig.isEmpty()) {
                                Text(
                                    text = "Esta asignatura todavía no tiene unidades registradas.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }

                            unidadesAsig.forEach { unidad ->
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
                                val tieneContenido = unidad.contenido.isNotBlank()
                                val tieneCuestionario = cantidadPreguntas > 0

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

                                        Text(
                                            text = "Contenido: ${if (tieneContenido) "Cargado" else "Pendiente"} • Cuestionario: ${if (tieneCuestionario) "$cantidadPreguntas pregunta(s)" else "Pendiente"}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (tieneContenido && tieneCuestionario) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )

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

                                        OutlinedButton(
                                            onClick = { abrirSubirContenido(unidad, asignatura.nombre) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                if (tieneContenido) {
                                                    "✎ Editar contenido"
                                                } else {
                                                    "＋ Subir contenido"
                                                }
                                            )
                                        }

                                        Spacer(Modifier.height(4.dp))

                                        OutlinedButton(
                                            onClick = { abrirSubirCuestionario(unidad, asignatura.nombre) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                if (tieneCuestionario) {
                                                    "✎ Editar cuestionario ($cantidadPreguntas)"
                                                } else {
                                                    "＋ Subir cuestionario"
                                                }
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
                                                    tituloUnidad = unidad.titulo,
                                                    nuevoLimite = config.limiteIntentos - 1
                                                )
                                            },
                                            onAumentar = {
                                                actualizarLimiteIntentos(
                                                    clave = clave,
                                                    configActual = config,
                                                    tituloUnidad = unidad.titulo,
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
                                                            detalleHistorial = "Unidad publicada por docente"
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
                                                unidadAEliminar = asignatura.nombre to unidad
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Eliminar unidad",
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
    // DIÁLOGO 1: CREAR NUEVA UNIDAD (SOLO ESTRUCTURA INICIAL)
    // =========================================================
    if (mostrarFormularioUnidad) {
        AlertDialog(
            onDismissRequest = { mostrarFormularioUnidad = false },
            title = { Text("Nueva unidad") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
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
                        value = tituloNuevaUnidad,
                        onValueChange = { tituloNuevaUnidad = it },
                        label = { Text("Título de la unidad *") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = descripcionNuevaUnidad,
                        onValueChange = { descripcionNuevaUnidad = it },
                        label = { Text("Descripción breve") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = tituloNuevaUnidad.isNotBlank(),
                    onClick = {
                        val tituloLimpio = tituloNuevaUnidad.trim()
                        val descLimpia = descripcionNuevaUnidad.trim()
                        val asigNombre = nombreAsignaturaDestino.ifBlank { "General" }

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
                                            contenido = "",
                                            preguntasJson = "[]",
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
                                        historial = "$fecha — Unidad creada por docente"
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
                                                contenido = "",
                                                preguntasJson = "[]",
                                                estado = "En revisión"
                                            )
                                        )
                                    } catch (_: Exception) {
                                    }
                                }
                                aviso = "Unidad '$tituloLimpio' creada. Ya puedes subir su contenido o cuestionario."
                                mostrarFormularioUnidad = false
                            } catch (_: Exception) {
                                aviso = "No se pudo guardar la unidad."
                            }
                        }
                    }
                ) {
                    Text("Crear unidad")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarFormularioUnidad = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // =========================================================
    // DIÁLOGO 2A: SUBIR / EDITAR CONTENIDO EDUCATIVO
    // =========================================================
    val unidadSubiendoContenido = unidadEditandoContenido
    if (unidadSubiendoContenido != null) {
        AlertDialog(
            onDismissRequest = { unidadEditandoContenido = null },
            title = { Text("Contenido: ${unidadSubiendoContenido.titulo}") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = contenidoEditado,
                        onValueChange = { contenidoEditado = it },
                        label = { Text("Contenido educativo de la unidad") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 5
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val contLimpio = contenidoEditado.trim()
                        val actualizada = unidadSubiendoContenido.copy(contenido = contLimpio)

                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    unidadDao.actualizar(actualizada)

                                    try {
                                        RetrofitClient.apiService.crearUnidad(
                                            UnidadDto(
                                                idAsignatura = actualizada.idAsignatura,
                                                asignaturaNombre = nombreAsignaturaContenido,
                                                titulo = actualizada.titulo,
                                                descripcion = actualizada.descripcion,
                                                contenido = contLimpio,
                                                preguntasJson = actualizada.preguntasJson,
                                                estado = revisionesUtp["$nombreAsignaturaContenido::${actualizada.titulo}"]?.estado ?: "En revisión"
                                            )
                                        )
                                    } catch (_: Exception) {
                                    }
                                }
                                aviso = "Contenido guardado en '${actualizada.titulo}'."
                                unidadEditandoContenido = null
                            } catch (_: Exception) {
                                aviso = "No se pudo guardar el contenido."
                            }
                        }
                    }
                ) {
                    Text("Guardar contenido")
                }
            },
            dismissButton = {
                TextButton(onClick = { unidadEditandoContenido = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // =========================================================
    // DIÁLOGO 2B: SUBIR / EDITAR CUESTIONARIO DE ALTERNATIVAS
    // =========================================================
    val unidadSubiendoCuestionario = unidadEditandoCuestionario
    if (unidadSubiendoCuestionario != null) {
        AlertDialog(
            onDismissRequest = { unidadEditandoCuestionario = null },
            title = { Text("Cuestionario: ${unidadSubiendoCuestionario.titulo}") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ConstructorCuestionarioAlternativas(preguntas = preguntasBorrador)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val jsonPreguntas = ConversorPreguntasJson.aJson(preguntasBorrador)
                        val actualizada = unidadSubiendoCuestionario.copy(preguntasJson = jsonPreguntas)

                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    unidadDao.actualizar(actualizada)

                                    try {
                                        RetrofitClient.apiService.crearUnidad(
                                            UnidadDto(
                                                idAsignatura = actualizada.idAsignatura,
                                                asignaturaNombre = nombreAsignaturaCuestionario,
                                                titulo = actualizada.titulo,
                                                descripcion = actualizada.descripcion,
                                                contenido = actualizada.contenido,
                                                preguntasJson = jsonPreguntas,
                                                estado = revisionesUtp["$nombreAsignaturaCuestionario::${actualizada.titulo}"]?.estado ?: "En revisión"
                                            )
                                        )
                                    } catch (_: Exception) {
                                    }
                                }
                                aviso = "Cuestionario guardado en '${actualizada.titulo}'."
                                unidadEditandoCuestionario = null
                            } catch (_: Exception) {
                                aviso = "No se pudo guardar el cuestionario."
                            }
                        }
                    }
                ) {
                    Text("Guardar cuestionario")
                }
            },
            dismissButton = {
                TextButton(onClick = { unidadEditandoCuestionario = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // =========================================================
    // DIÁLOGO 3: CONFIRMAR ELIMINACIÓN DE UNIDAD
    // =========================================================
    val pendienteEliminar = unidadAEliminar
    if (pendienteEliminar != null) {
        val (nombreAsigEliminar, unidadEliminar) = pendienteEliminar
        AlertDialog(
            onDismissRequest = { unidadAEliminar = null },
            title = { Text("Eliminar unidad") },
            text = {
                Text("¿Seguro que deseas eliminar la unidad '${unidadEliminar.titulo}' de $nombreAsigEliminar?")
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
                                aviso = "Unidad '${unidadEliminar.titulo}' eliminada."
                            } catch (_: Exception) {
                                aviso = "No se pudo eliminar la unidad."
                            } finally {
                                unidadAEliminar = null
                            }
                        }
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { unidadAEliminar = null }) {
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