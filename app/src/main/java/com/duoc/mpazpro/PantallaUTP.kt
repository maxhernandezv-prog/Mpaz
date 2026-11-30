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

    var nombreAsignatura by remember { mutableStateOf("") }
    var descripcionAsignatura by remember { mutableStateOf("") }
    var tituloUnidad by remember { mutableStateOf("") }
    var descripcionUnidad by remember { mutableStateOf("") }
    var contenidoUnidad by remember { mutableStateOf("") }

    var mostrarFormularioAsignatura by remember { mutableStateOf(false) }
    var mostrarFormularioUnidad by remember { mutableStateOf(false) }

    var confirmacion by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf("") }
    var cargando by remember { mutableStateOf(false) }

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
            text = "Crea asignaturas/unidades, autoriza material para el docente o publícalo directamente.",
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
                Text("Asignaturas creadas en sistema: ${asignaturasGuardadas.size}")
                Text("Asignaturas base: ${asignaturas.size}")
                Text("Unidades autorizadas listas para docente: ${revisiones.values.count { it.estado == "Autorizado" }}")
                Text("Unidades publicadas (Docente / UTP): ${revisiones.values.count { it.estado == "Publicado" }}")
            }
        }

        Spacer(Modifier.height(16.dp))

        // =========================================================
        // SECCIÓN 1: CREACIÓN Y AUTORIZACIÓN DE ASIGNATURAS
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
            "Asignaturas y unidades creadas (Base de Datos)",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )

        Text(
            "Aquí aparecen las asignaturas creadas por UTP y las unidades propuestas por docentes.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(8.dp))

        if (asignaturasGuardadas.isEmpty()) {
            Text(
                "Todavía no hay asignaturas creadas en la base de datos.",
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        asignaturasGuardadas.forEach { asignatura ->
            val estaSeleccionada = asignaturaSeleccionada?.idAsignatura == asignatura.idAsignatura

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
                                    contenidoUnidad = ""
                                    mostrarFormularioUnidad = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("＋ Crear unidad")
                            }

                            OutlinedButton(
                                onClick = { confirmacion = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Eliminar asignatura")
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        if (unidadesGuardadas.isEmpty()) {
                            Text(
                                "Esta asignatura aún no tiene unidades registradas.",
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }

                        unidadesGuardadas.forEach { unidad ->
                            val clave = "${asignatura.nombre}::${unidad.titulo}"
                            val revision = revisionActual(clave, asignatura.nombre, unidad.titulo)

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
                                    if (unidad.contenido.isNotBlank()) {
                                        Text(
                                            text = unidad.contenido,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp)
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

                                    // Acciones de UTP: Autorizar para docente O Publicar directamente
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
                                                    aviso = "Escribe una observación antes de deshabilitar o pedir correcciones."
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
        // SECCIÓN 2: REVISIÓN DEL MATERIAL INICIAL (COMPRIMIDO)
        // =========================================================
        Text(
            "Revisión del material inicial",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )

        Text(
            "Autoriza las unidades base para el docente o publícalas directamente para los estudiantes.",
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
            asignatura.nombre to unidadesFiltradas
        }.filter { it.second.isNotEmpty() }

        asignaturasAgrupadas.forEach { (nombreAsig, unidades) ->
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
                                text = "${unidades.size} unidad(es)",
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
                                                    "Contenido autorizado por UTP"
                                                )
                                            },
                                            enabled = revision.estado != "Autorizado" && revision.estado != "Publicado",
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (revision.estado == "Autorizado") {
                                                    "✓ Autorizado"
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
                                                    "Contenido publicado directamente por UTP"
                                                )
                                            },
                                            enabled = revision.estado != "Publicado",
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (revision.estado == "Publicado") {
                                                    "✓ Publicado"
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

        if (aviso.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = aviso,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
    }

    // Diálogo crear asignatura
    if (mostrarFormularioAsignatura) {
        AlertDialog(
            onDismissRequest = { mostrarFormularioAsignatura = false },
            title = { Text("Nueva asignatura") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nombreAsignatura,
                        onValueChange = { nombreAsignatura = it },
                        label = { Text("Nombre de la asignatura") },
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
                TextButton(
                    enabled = nombreAsignatura.isNotBlank() && !cargando,
                    onClick = {
                        scope.launch {
                            cargando = true
                            try {
                                withContext(Dispatchers.IO) {
                                    asignaturaDao.insertar(
                                        Asignatura(
                                            nombre = nombreAsignatura.trim(),
                                            descripcion = descripcionAsignatura.trim(),
                                            publicada = false
                                        )
                                    )
                                }
                                aviso = "Asignatura creada correctamente."
                                mostrarFormularioAsignatura = false
                            } catch (_: Exception) {
                                aviso = "No se pudo crear la asignatura. Verifica que no esté duplicada."
                            } finally {
                                cargando = false
                            }
                        }
                    }
                ) {
                    Text(if (cargando) "Guardando..." else "Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarFormularioAsignatura = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo crear unidad
    if (mostrarFormularioUnidad && asignaturaSeleccionada != null) {
        AlertDialog(
            onDismissRequest = { mostrarFormularioUnidad = false },
            title = { Text("Nueva unidad en ${asignaturaSeleccionada!!.nombre}") },
            text = {
                Column(
                    modifier = Modifier
                        .height(340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = tituloUnidad,
                        onValueChange = { tituloUnidad = it },
                        label = { Text("Título de la unidad") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = descripcionUnidad,
                        onValueChange = { descripcionUnidad = it },
                        label = { Text("Descripción") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = contenidoUnidad,
                        onValueChange = { contenidoUnidad = it },
                        label = { Text("Contenido educativo") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    Text(
                        "Al crearse, quedará lista para autorizarse al docente o publicarse directamente.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = tituloUnidad.isNotBlank() && !cargando,
                    onClick = {
                        val seleccionada = asignaturaSeleccionada ?: return@TextButton
                        val tituloLimpio = tituloUnidad.trim()
                        val clave = "${seleccionada.nombre}::$tituloLimpio"
                        val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

                        scope.launch {
                            cargando = true
                            try {
                                withContext(Dispatchers.IO) {
                                    unidadDao.insertar(
                                        Unidad(
                                            idAsignatura = seleccionada.idAsignatura,
                                            titulo = tituloLimpio,
                                            descripcion = descripcionUnidad.trim(),
                                            contenido = contenidoUnidad.trim()
                                        )
                                    )
                                    revisionDao.guardar(
                                        RevisionUtp(
                                            clave = clave,
                                            asignatura = seleccionada.nombre,
                                            unidadTitulo = tituloLimpio,
                                            estado = "En revisión",
                                            historial = "$fecha — Unidad creada por UTP"
                                        )
                                    )
                                }
                                revisiones[clave] = RevisionUtp(
                                    clave = clave,
                                    asignatura = seleccionada.nombre,
                                    unidadTitulo = tituloLimpio,
                                    estado = "En revisión",
                                    historial = "$fecha — Unidad creada por UTP"
                                )
                                aviso = "Unidad creada correctamente."
                                mostrarFormularioUnidad = false
                            } catch (_: Exception) {
                                aviso = "No se pudo crear la unidad."
                            } finally {
                                cargando = false
                            }
                        }
                    }
                ) {
                    Text(if (cargando) "Guardando..." else "Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarFormularioUnidad = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo confirmar eliminación de asignatura
    if (confirmacion && asignaturaSeleccionada != null) {
        AlertDialog(
            onDismissRequest = { confirmacion = false },
            title = { Text("Eliminar asignatura") },
            text = {
                Text("¿Deseas eliminar '${asignaturaSeleccionada!!.nombre}' y sus unidades asociadas?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val seleccionada = asignaturaSeleccionada ?: return@TextButton
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    asignaturaDao.eliminar(seleccionada)
                                }
                                asignaturaSeleccionada = null
                                confirmacion = false
                                aviso = "Asignatura eliminada."
                            } catch (_: Exception) {
                                confirmacion = false
                                aviso = "No se pudo eliminar la asignatura."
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