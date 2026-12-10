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
import com.duoc.mpazpro.data.MpazDatabase
import com.duoc.mpazpro.data.RevisionUtp
import com.duoc.mpazpro.data.Unidad
import com.duoc.mpazpro.network.AsignaturaDto
import com.duoc.mpazpro.network.RetrofitClient
import com.duoc.mpazpro.network.UnidadDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PantallaUTP(asignaturas: List<AsignaturaEducativa> = emptyList()) {
    val context = LocalContext.current

    val database = remember(context) {
        MpazDatabase.obtenerInstancia(context)
    }

    val revisionDao = remember(database) { database.revisionUtpDao() }
    val asignaturaDao = remember(database) { database.asignaturaDao() }
    val unidadDao = remember(database) { database.unidadDao() }

    val scope = rememberCoroutineScope()

    val asignaturasGuardadas by asignaturaDao.obtenerTodas().collectAsState(initial = emptyList())

    var asignaturaSeleccionada by remember { mutableStateOf<Asignatura?>(null) }

    // Estados para crear asignatura
    var nombreAsignatura by remember { mutableStateOf("") }
    var descripcionAsignatura by remember { mutableStateOf("") }
    var mostrarFormularioAsignatura by remember { mutableStateOf(false) }

    // Estados para crear unidad (Paso 1: solo estructura básica)
    var tituloUnidad by remember { mutableStateOf("") }
    var descripcionUnidad by remember { mutableStateOf("") }
    var mostrarFormularioUnidad by remember { mutableStateOf(false) }

    // Estados para subir/editar CONTENIDO (Paso 2A)
    var unidadEditandoContenido by remember { mutableStateOf<Unidad?>(null) }
    var nombreAsignaturaContenido by remember { mutableStateOf("") }
    var contenidoEditado by remember { mutableStateOf("") }

    // Estados para subir/editar CUESTIONARIO (Paso 2B)
    var unidadEditandoCuestionario by remember { mutableStateOf<Unidad?>(null) }
    var nombreAsignaturaCuestionario by remember { mutableStateOf("") }
    val preguntasBorrador = remember { mutableStateListOf<PreguntaBorrador>() }

    var confirmacion by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf("") }
    var filtro by remember { mutableStateOf("Todos") }

    val revisiones = remember { mutableStateMapOf<String, RevisionUtp>() }

    val unidadesGuardadas by remember(asignaturaSeleccionada?.idAsignatura) {
        val seleccionada = asignaturaSeleccionada
        if (seleccionada == null) {
            flowOf(emptyList<Unidad>())
        } else {
            unidadDao.obtenerPorAsignatura(seleccionada.idAsignatura)
        }
    }.collectAsState(initial = emptyList())

    val filtros = listOf(
        "Todos",
        "En revisión",
        "Autorizado",
        "Publicado",
        "Deshabilitado"
    )

    // Precargar las asignaturas base en Room si no existen
    LaunchedEffect(asignaturas) {
        if (asignaturas.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                asignaturas.forEach { asigBase ->
                    val existente = asignaturaDao.obtenerPorNombre(asigBase.nombre)
                    if (existente == null) {
                        asignaturaDao.insertar(
                            Asignatura(
                                nombre = asigBase.nombre,
                                descripcion = asigBase.descripcion,
                                publicada = true
                            )
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(revisionDao) {
        try {
            withContext(Dispatchers.IO) {
                revisionDao.obtenerTodas()
            }.forEach {
                revisiones[it.clave] = it
            }
        } catch (_: Exception) {
            aviso = "No se pudieron cargar las revisiones anteriores."
        }
    }

    fun revisionActual(
        clave: String,
        asignatura: String,
        titulo: String
    ): RevisionUtp {
        return revisiones[clave] ?: RevisionUtp(
            clave = clave,
            asignatura = asignatura,
            unidadTitulo = titulo
        )
    }

    fun guardarRevision(revision: RevisionUtp) {
        revisiones[revision.clave] = revision

        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    revisionDao.guardar(revision)
                }
                aviso = "Revisión actualizada."
            } catch (_: Exception) {
                aviso = "No se pudo guardar la revisión."
            }
        }
    }

    fun cambiarEstado(
        clave: String,
        asignatura: String,
        titulo: String,
        nuevoEstado: String,
        detalle: String
    ) {
        val anterior = revisionActual(clave, asignatura, titulo)

        val fecha = SimpleDateFormat(
            "dd/MM/yyyy HH:mm",
            Locale.getDefault()
        ).format(Date())

        val entrada = "$fecha — $detalle"
        val historial = if (anterior.historial.isBlank()) {
            entrada
        } else {
            "${anterior.historial}\n$entrada"
        }

        guardarRevision(
            anterior.copy(
                estado = nuevoEstado,
                historial = historial
            )
        )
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
            .padding(bottom = 20.dp)
    ) {
        Text(
            text = "Panel UTP",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(6.dp))

        Text(
            text = "Crea asignaturas y unidades, sube su contenido y cuestionario por separado y autoriza el material.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(16.dp))

        // Resumen general
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Resumen Pedagógico", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Asignaturas en sistema: ${asignaturasGuardadas.size}")
                Text("Asignaturas material inicial: ${asignaturas.size}")
                Text("Unidades autorizadas listas para docente: ${revisiones.values.count { it.estado == "Autorizado" }}")
                Text("Unidades publicadas (Docente / UTP): ${revisiones.values.count { it.estado == "Publicado" }}")
            }
        }

        Spacer(Modifier.height(16.dp))

        if (aviso.isNotBlank()) {
            Text(
                text = aviso,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // =========================================================
        // SECCIÓN 1: CREACIÓN DE ASIGNATURAS Y UNIDADES
        // =========================================================
        Button(
            onClick = {
                nombreAsignatura = ""
                descripcionAsignatura = ""
                mostrarFormularioAsignatura = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("＋ Crear nueva asignatura")
        }

        Spacer(Modifier.height(12.dp))

        Text(
            "Asignaturas y unidades (Base de Datos)",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )

        Text(
            "Crea unidades en cada asignatura y sube su contenido y cuestionario por separado.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(8.dp))

        if (asignaturasGuardadas.isEmpty()) {
            Text(
                "Cargando asignaturas...",
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        asignaturasGuardadas.forEach { asignatura ->
            val estaSeleccionada = asignaturaSeleccionada?.idAsignatura == asignatura.idAsignatura
            val esDelMaterialInicial = asignaturas.any {
                it.nombre.equals(asignatura.nombre, ignoreCase = true)
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (estaSeleccionada) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = asignatura.nombre,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            if (asignatura.descripcion.isNotBlank()) {
                                Text(asignatura.descripcion, fontSize = 13.sp)
                            }
                        }

                        TextButton(
                            onClick = {
                                asignaturaSeleccionada = if (estaSeleccionada) null else asignatura
                                aviso = ""
                            }
                        ) {
                            Text(if (estaSeleccionada) "▲ Cerrar" else "▼ Gestionar")
                        }
                    }

                    if (estaSeleccionada) {
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    tituloUnidad = ""
                                    descripcionUnidad = ""
                                    mostrarFormularioUnidad = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("＋ Crear unidad")
                            }

                            if (!esDelMaterialInicial) {
                                OutlinedButton(
                                    onClick = { confirmacion = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Eliminar asignatura")
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        if (unidadesGuardadas.isEmpty()) {
                            Text(
                                "Esta asignatura aún no tiene unidades creadas.",
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }

                        unidadesGuardadas.forEach { unidad ->
                            val clave = "${asignatura.nombre}::${unidad.titulo}"
                            val revision = revisionActual(clave, asignatura.nombre, unidad.titulo)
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

                                    if (unidad.contenido.isNotBlank()) {
                                        Text(
                                            text = unidad.contenido,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp)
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

                                    Spacer(Modifier.height(6.dp))

                                    Text(
                                        text = "Estado de revisión: ${revision.estado}",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    OutlinedTextField(
                                        value = revision.observacion,
                                        onValueChange = { texto ->
                                            guardarRevision(
                                                revision.copy(observacion = texto)
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("Observaciones UTP") },
                                        minLines = 2
                                    )

                                    Spacer(Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                cambiarEstado(
                                                    clave,
                                                    asignatura.nombre,
                                                    unidad.titulo,
                                                    "Autorizado",
                                                    "Unidad autorizada por UTP para publicación docente"
                                                )
                                            },
                                            enabled = revision.estado != "Autorizado" && revision.estado != "Publicado",
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (revision.estado == "Autorizado") {
                                                    "✓ Autorizada"
                                                } else {
                                                    "Autorizar"
                                                }
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                cambiarEstado(
                                                    clave,
                                                    asignatura.nombre,
                                                    unidad.titulo,
                                                    "Publicado",
                                                    "Unidad publicada directamente por UTP"
                                                )
                                            },
                                            enabled = revision.estado != "Publicado",
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (revision.estado == "Publicado") {
                                                    "✓ Publicada"
                                                } else {
                                                    "Publicar ya"
                                                }
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(4.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val obs = revision.observacion.trim()
                                                if (obs.isBlank()) {
                                                    aviso = "Escribe una observación antes de deshabilitar o solicitar correcciones."
                                                } else {
                                                    cambiarEstado(
                                                        clave,
                                                        asignatura.nombre,
                                                        unidad.titulo,
                                                        "Deshabilitado",
                                                        "Deshabilitado por UTP: $obs"
                                                    )
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Deshabilitar")
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    try {
                                                        withContext(Dispatchers.IO) {
                                                            unidadDao.eliminar(unidad)
                                                        }
                                                        aviso = "Unidad eliminada."
                                                    } catch (_: Exception) {
                                                        aviso = "No se pudo eliminar la unidad."
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Eliminar")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))

        // =========================================================
        // SECCIÓN 2: REVISIÓN DEL MATERIAL INICIAL
        // =========================================================
        Text(
            "Revisión del material inicial",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )

        Text(
            "Autoriza las unidades base para el docente, publícalas o solicita correcciones.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            filtros.take(3).forEach { opcion ->
                FilterChip(
                    selected = filtro == opcion,
                    onClick = { filtro = opcion },
                    label = { Text(opcion) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            filtros.drop(3).forEach { opcion ->
                FilterChip(
                    selected = filtro == opcion,
                    onClick = { filtro = opcion },
                    label = { Text(opcion) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        val asignaturasAgrupadas = asignaturas.map { asignatura ->
            val unidadesFiltradas = asignatura.unidades.filter { unidad ->
                val clave = "${asignatura.nombre}::${unidad.titulo}"
                filtro == "Todos" || revisionActual(clave, asignatura.nombre, unidad.titulo).estado == filtro
            }
            asignatura to unidadesFiltradas
        }.filter { it.second.isNotEmpty() }

        asignaturasAgrupadas.forEach { (asignaturaBase, unidadesBase) ->
            val nombreAsig = asignaturaBase.nombre
            var desplegado by remember { mutableStateOf(false) }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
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
                                text = nombreAsig,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${unidadesBase.size} unidad(es)",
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
                            val clave = "$nombreAsig::${unidad.titulo}"
                            val revision = revisionActual(clave, nombreAsig, unidad.titulo)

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
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    OutlinedTextField(
                                        value = revision.observacion,
                                        onValueChange = { texto ->
                                            guardarRevision(
                                                revision.copy(observacion = texto)
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("Observaciones UTP") },
                                        minLines = 2
                                    )

                                    Spacer(Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                cambiarEstado(
                                                    clave,
                                                    nombreAsig,
                                                    unidad.titulo,
                                                    "Autorizado",
                                                    "Unidad autorizada por UTP"
                                                )
                                            },
                                            enabled = revision.estado != "Autorizado" && revision.estado != "Publicado",
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (revision.estado == "Autorizado") {
                                                    "✓ Autorizada"
                                                } else {
                                                    "Autorizar"
                                                }
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                cambiarEstado(
                                                    clave,
                                                    nombreAsig,
                                                    unidad.titulo,
                                                    "Publicado",
                                                    "Unidad publicada directamente por UTP"
                                                )
                                            },
                                            enabled = revision.estado != "Publicado",
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (revision.estado == "Publicado") {
                                                    "✓ Publicada"
                                                } else {
                                                    "Publicar ya"
                                                }
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(4.dp))

                                    OutlinedButton(
                                        onClick = {
                                            val obs = revision.observacion.trim()
                                            if (obs.isBlank()) {
                                                aviso = "Escribe una observación antes de deshabilitar o solicitar correcciones."
                                            } else {
                                                cambiarEstado(
                                                    clave,
                                                    nombreAsig,
                                                    unidad.titulo,
                                                    "Deshabilitado",
                                                    "Deshabilitado por UTP: $obs"
                                                )
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Deshabilitar / Pedir correcciones")
                                    }

                                    revision.historial
                                        .split("\n")
                                        .filter { it.isNotBlank() }
                                        .forEach { entrada ->
                                            Text(
                                                text = entrada,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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

    // =========================================================
    // DIÁLOGO 1: CREAR NUEVA ASIGNATURA
    // =========================================================
    if (mostrarFormularioAsignatura) {
        AlertDialog(
            onDismissRequest = { mostrarFormularioAsignatura = false },
            title = { Text("Nueva asignatura") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nombreAsignatura,
                        onValueChange = { nombreAsignatura = it },
                        label = { Text("Nombre de la asignatura *") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = descripcionAsignatura,
                        onValueChange = { descripcionAsignatura = it },
                        label = { Text("Descripción") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = nombreAsignatura.isNotBlank(),
                    onClick = {
                        val nombreLimpio = nombreAsignatura.trim()
                        val descLimpia = descripcionAsignatura.trim()
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    val existente = asignaturaDao.obtenerPorNombre(nombreLimpio)
                                    if (existente == null) {
                                        asignaturaDao.insertar(
                                            Asignatura(
                                                nombre = nombreLimpio,
                                                descripcion = descLimpia,
                                                publicada = true
                                            )
                                        )
                                        try {
                                            RetrofitClient.apiService.crearAsignatura(
                                                AsignaturaDto(
                                                    nombre = nombreLimpio,
                                                    descripcion = descLimpia,
                                                    publicada = true
                                                )
                                            )
                                        } catch (_: Exception) {
                                        }
                                    }
                                }
                                aviso = "Asignatura '$nombreLimpio' creada."
                                mostrarFormularioAsignatura = false
                            } catch (_: Exception) {
                                aviso = "No se pudo crear la asignatura."
                            }
                        }
                    }
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarFormularioAsignatura = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // =========================================================
    // DIÁLOGO 2: CREAR NUEVA UNIDAD (SOLO ESTRUCTURA INICIAL)
    // =========================================================
    if (mostrarFormularioUnidad && asignaturaSeleccionada != null) {
        val asigActual = asignaturaSeleccionada!!

        AlertDialog(
            onDismissRequest = { mostrarFormularioUnidad = false },
            title = { Text("Nueva unidad en ${asigActual.nombre}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Crea la unidad ahora y sube su contenido educativo y cuestionario más adelante.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = tituloUnidad,
                        onValueChange = { tituloUnidad = it },
                        label = { Text("Título de la unidad *") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = descripcionUnidad,
                        onValueChange = { descripcionUnidad = it },
                        label = { Text("Descripción breve") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = tituloUnidad.isNotBlank(),
                    onClick = {
                        val tituloLimpio = tituloUnidad.trim()
                        val descLimpia = descripcionUnidad.trim()

                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    unidadDao.insertar(
                                        Unidad(
                                            idAsignatura = asigActual.idAsignatura,
                                            titulo = tituloLimpio,
                                            descripcion = descLimpia,
                                            contenido = "",
                                            preguntasJson = "[]",
                                            publicada = true
                                        )
                                    )

                                    val clave = "${asigActual.nombre}::$tituloLimpio"
                                    val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                                        .format(Date())
                                    val rev = RevisionUtp(
                                        clave = clave,
                                        asignatura = asigActual.nombre,
                                        unidadTitulo = tituloLimpio,
                                        estado = "En revisión",
                                        observacion = "",
                                        historial = "$fecha — Unidad creada por UTP"
                                    )
                                    revisionDao.guardar(rev)
                                    revisiones[clave] = rev

                                    try {
                                        RetrofitClient.apiService.crearUnidad(
                                            UnidadDto(
                                                idAsignatura = asigActual.idAsignatura,
                                                asignaturaNombre = asigActual.nombre,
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
    // DIÁLOGO 3A: SUBIR / EDITAR CONTENIDO EDUCATIVO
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
                                                estado = revisiones["$nombreAsignaturaContenido::${actualizada.titulo}"]?.estado ?: "En revisión"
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
    // DIÁLOGO 3B: SUBIR / EDITAR CUESTIONARIO DE ALTERNATIVAS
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
                                                estado = revisiones["$nombreAsignaturaCuestionario::${actualizada.titulo}"]?.estado ?: "En revisión"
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
    // DIÁLOGO 4: CONFIRMAR ELIMINACIÓN DE ASIGNATURA
    // =========================================================
    if (confirmacion && asignaturaSeleccionada != null) {
        val asigEliminar = asignaturaSeleccionada!!
        AlertDialog(
            onDismissRequest = { confirmacion = false },
            title = { Text("Eliminar asignatura") },
            text = {
                Text("¿Seguro que deseas eliminar '${asigEliminar.nombre}' y todas sus unidades asociadas?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    asignaturaDao.eliminar(asigEliminar)
                                }
                                asignaturaSeleccionada = null
                                aviso = "Asignatura eliminada."
                            } catch (_: Exception) {
                                aviso = "No se pudo eliminar la asignatura."
                            } finally {
                                confirmacion = false
                            }
                        }
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmacion = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}