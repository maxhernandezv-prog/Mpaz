package com.duoc.mpazpro.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duoc.mpazpro.AsignaturaEducativa
import com.duoc.mpazpro.PreguntaEducativa
import com.duoc.mpazpro.UnidadEducativa
import com.duoc.mpazpro.data.CalificacionUnidad
import com.duoc.mpazpro.data.MpazDatabase
import com.duoc.mpazpro.data.RevisionUtp
import com.duoc.mpazpro.data.Unidad
import com.duoc.mpazpro.network.RegistroProgresoDto
import com.duoc.mpazpro.network.RetrofitClient
import com.duoc.mpazpro.ui.components.ConversorPreguntasJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// -------------------------------------------------------------------
// ALMACENAMIENTO LOCAL OFFLINE Y DETECCIÓN DE CONEXIÓN
// -------------------------------------------------------------------
private object AlmacenOfflineEstudiante {
    private const val PREFS_NAME = "mpaz_offline_recursos"
    private const val KEY_DESCARGAS = "unidades_descargadas_json"
    private const val KEY_COMPLETADAS = "unidades_completadas_set"

    fun hayConexionInternet(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val red = cm.activeNetwork ?: return false
        val capacidades = cm.getNetworkCapabilities(red) ?: return false
        return capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun guardarUnidadOffline(context: Context, asignatura: String, unidad: UnidadEducativa) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DESCARGAS, "{}") ?: "{}"
        val root = JSONObject(raw)

        val clave = "$asignatura::${unidad.titulo}"
        val objUnidad = JSONObject().apply {
            put("asignatura", asignatura)
            put("titulo", unidad.titulo)
            put("descripcion", unidad.descripcion)
            put("contenido", unidad.contenido)

            val arrPreguntas = JSONArray()
            unidad.preguntas.forEach { p ->
                val objP = JSONObject().apply {
                    put("enunciado", p.enunciado)
                    put("indiceCorrecto", p.indiceCorrecto)
                    put("explicacion", p.explicacion)
                    val arrOp = JSONArray()
                    p.opciones.forEach { arrOp.put(it) }
                    put("opciones", arrOp)
                }
                arrPreguntas.put(objP)
            }
            put("preguntas", arrPreguntas)
        }

        root.put(clave, objUnidad)
        prefs.edit().putString(KEY_DESCARGAS, root.toString()).apply()
    }

    fun obtenerTodasDescargadas(context: Context): Map<String, Pair<String, UnidadEducativa>> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DESCARGAS, "{}") ?: "{}"
        val root = JSONObject(raw)
        val resultado = linkedMapOf<String, Pair<String, UnidadEducativa>>()

        val keys = root.keys()
        while (keys.hasNext()) {
            val clave = keys.next()
            val obj = root.optJSONObject(clave) ?: continue
            val asignatura = obj.optString("asignatura")
            val titulo = obj.optString("titulo")
            val descripcion = obj.optString("descripcion")
            val contenido = obj.optString("contenido")

            val preguntas = mutableListOf<PreguntaEducativa>()
            val arrP = obj.optJSONArray("preguntas") ?: JSONArray()
            for (i in 0 until arrP.length()) {
                val pObj = arrP.optJSONObject(i) ?: continue
                val opciones = mutableListOf<String>()
                val arrOp = pObj.optJSONArray("opciones") ?: JSONArray()
                for (j in 0 until arrOp.length()) {
                    opciones.add(arrOp.optString(j))
                }
                preguntas.add(
                    PreguntaEducativa(
                        enunciado = pObj.optString("enunciado"),
                        opciones = opciones,
                        indiceCorrecto = pObj.optInt("indiceCorrecto", 0),
                        explicacion = pObj.optString("explicacion")
                    )
                )
            }

            resultado[clave] = asignatura to UnidadEducativa(
                titulo = titulo,
                descripcion = descripcion,
                contenido = contenido,
                preguntas = preguntas
            )
        }
        return resultado
    }

    fun marcarUnidadCompletada(context: Context, claveUnidad: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val actuales = prefs.getStringSet(KEY_COMPLETADAS, emptySet())?.toMutableSet() ?: mutableSetOf()
        actuales.add(claveUnidad)
        prefs.edit().putStringSet(KEY_COMPLETADAS, actuales).apply()
    }

    fun obtenerClavesCompletadas(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_COMPLETADAS, emptySet()) ?: emptySet()
    }
}

// -------------------------------------------------------------------
// ESTILOS INFANTILES POR ASIGNATURA
// -------------------------------------------------------------------
private data class EstiloAsignaturaInfantil(
    val colorPrincipal: Color,
    val colorFondoSuave: Color,
    val icono: ImageVector,
    val insignia: String
)

private fun obtenerEstiloAsignatura(nombre: String): EstiloAsignaturaInfantil {
    val n = nombre.lowercase()
    return when {
        n.contains("lenguaje") || n.contains("lectura") || n.contains("comunic") -> EstiloAsignaturaInfantil(
            colorPrincipal = Color(0xFFFF7043),
            colorFondoSuave = Color(0xFFFFF3E0),
            icono = Icons.AutoMirrored.Filled.MenuBook,
            insignia = "📖 Cuentos y Letras"
        )
        n.contains("matem") || n.contains("númer") || n.contains("calcul") -> EstiloAsignaturaInfantil(
            colorPrincipal = Color(0xFF29B6F6),
            colorFondoSuave = Color(0xFFE1F5FE),
            icono = Icons.Filled.Calculate,
            insignia = "🔢 Números y Juegos"
        )
        n.contains("ciencia") || n.contains("natural") || n.contains("biolog") -> EstiloAsignaturaInfantil(
            colorPrincipal = Color(0xFF66BB6A),
            colorFondoSuave = Color(0xFFE8F5E9),
            icono = Icons.Filled.Eco,
            insignia = "🌱 Naturaleza Viva"
        )
        n.contains("historia") || n.contains("sociedad") || n.contains("geograf") -> EstiloAsignaturaInfantil(
            colorPrincipal = Color(0xFFAB47BC),
            colorFondoSuave = Color(0xFFF3E5F5),
            icono = Icons.Filled.Public,
            insignia = "🌍 Viaje en el Tiempo"
        )
        else -> EstiloAsignaturaInfantil(
            colorPrincipal = Color(0xFFFFCA28),
            colorFondoSuave = Color(0xFFFFFDE7),
            icono = Icons.Filled.School,
            insignia = "⭐ Aventura Nueva"
        )
    }
}

// -------------------------------------------------------------------
// CÁLCULO DE NOTA ESCALA CHILENA (1.0 A 7.0 - 60% EXIGENCIA)
// -------------------------------------------------------------------
private fun calcularNotaChilena(
    correctas: Int,
    total: Int,
    exigencia: Float = 0.60f
): Double {
    if (total <= 0) return 1.0
    val puntajeMinimoAprobacion = total * exigencia
    val nota = if (correctas < puntajeMinimoAprobacion) {
        1.0 + 3.0 * (correctas / puntajeMinimoAprobacion)
    } else {
        4.0 + 3.0 * ((correctas - puntajeMinimoAprobacion) / (total - puntajeMinimoAprobacion))
    }
    return String.format(Locale.US, "%.1f", nota.coerceIn(1.0, 7.0)).toDouble()
}

@Composable
fun PantallaActividadEstudiante(
    asignaturas: List<AsignaturaEducativa>,
    nombreEstudiante: String = "Estudiante"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember(context) { MpazDatabase.obtenerInstancia(context) }
    val revisionDao = remember(db) { db.revisionUtpDao() }
    val asignaturaDao = remember(db) { db.asignaturaDao() }
    val unidadDao = remember(db) { db.unidadDao() }
    val calificacionDao = remember(db) { db.calificacionUnidadDao() }

    val asignaturasDb by asignaturaDao.obtenerTodas().collectAsState(initial = emptyList())
    val unidadesPorAsignaturaDb = remember { mutableStateMapOf<Long, List<Unidad>>() }
    val revisionesUtp = remember { mutableStateMapOf<String, RevisionUtp>() }

    var clavesDescargadas by remember {
        mutableStateOf(AlmacenOfflineEstudiante.obtenerTodasDescargadas(context))
    }
    var clavesCompletadas by remember {
        mutableStateOf(AlmacenOfflineEstudiante.obtenerClavesCompletadas(context))
    }
    var sinConexion by remember {
        mutableStateOf(!AlmacenOfflineEstudiante.hayConexionInternet(context))
    }
    var mensajeDescarga by remember { mutableStateOf("") }

    var unidadSeleccionada by remember { mutableStateOf<Pair<String, UnidadEducativa>?>(null) }
    var cargando by remember { mutableStateOf(true) }

    LaunchedEffect(revisionDao, asignaturasDb) {
        sinConexion = !AlmacenOfflineEstudiante.hayConexionInternet(context)
        try {
            withContext(Dispatchers.IO) {
                revisionDao.obtenerTodas().forEach { revision ->
                    revisionesUtp[revision.clave] = revision
                }
                if (!sinConexion) {
                    val pendientes = calificacionDao.obtenerPendientes()
                    pendientes.forEach { p ->
                        try {
                            val resp = RetrofitClient.apiService.guardarProgreso(
                                RegistroProgresoDto(
                                    estudianteNombre = p.estudianteNombre,
                                    asignatura = p.asignatura,
                                    unidadTitulo = p.unidadTitulo,
                                    correctas = p.correctas,
                                    totalPreguntas = p.totalPreguntas,
                                    nota = p.nota,
                                    aprobado = p.aprobado,
                                    fecha = p.fecha
                                )
                            )
                            if (resp.isSuccessful) {
                                calificacionDao.marcarSincronizada(p.idRegistro)
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            cargando = false
        }
    }

    asignaturasDb.forEach { asigDb ->
        val listaUnidades by unidadDao
            .obtenerPorAsignatura(asigDb.idAsignatura)
            .collectAsState(initial = emptyList())
        unidadesPorAsignaturaDb[asigDb.idAsignatura] = listaUnidades
    }

    val actual = unidadSeleccionada
    if (actual != null) {
        VistaDetalleActividadInfantil(
            nombreAsignatura = actual.first,
            unidad = actual.second,
            nombreEstudiante = nombreEstudiante,
            onActividadCompletada = { claveCompletada ->
                AlmacenOfflineEstudiante.marcarUnidadCompletada(context, claveCompletada)
                clavesCompletadas = AlmacenOfflineEstudiante.obtenerClavesCompletadas(context)
            },
            onGuardarCalificacion = { calificacion ->
                scope.launch(Dispatchers.IO) {
                    val idLocal = calificacionDao.insertar(calificacion)
                    try {
                        val resp = RetrofitClient.apiService.guardarProgreso(
                            RegistroProgresoDto(
                                estudianteNombre = calificacion.estudianteNombre,
                                asignatura = calificacion.asignatura,
                                unidadTitulo = calificacion.unidadTitulo,
                                correctas = calificacion.correctas,
                                totalPreguntas = calificacion.totalPreguntas,
                                nota = calificacion.nota,
                                aprobado = calificacion.aprobado,
                                fecha = calificacion.fecha
                            )
                        )
                        if (resp.isSuccessful) {
                            calificacionDao.marcarSincronizada(idLocal)
                        }
                    } catch (_: Exception) {
                    }
                }
            },
            onVolver = { unidadSeleccionada = null }
        )
        return
    }

    val catalogoUnificado: List<AsignaturaEducativa> = remember(
        asignaturas,
        asignaturasDb,
        unidadesPorAsignaturaDb.toMap(),
        revisionesUtp.toMap(),
        clavesDescargadas,
        sinConexion
    ) {
        val mapaPorNombre = linkedMapOf<String, MutableList<UnidadEducativa>>()
        val descripciones = mutableMapOf<String, String>()

        if (sinConexion) {
            clavesDescargadas.values.forEach { (nombreAsig, unidad) ->
                val lista = mapaPorNombre.getOrPut(nombreAsig) { mutableListOf() }
                if (lista.none { it.titulo == unidad.titulo }) {
                    lista.add(unidad)
                }
            }
        } else {
            asignaturas.forEach { asig ->
                descripciones[asig.nombre] = asig.descripcion
                val publicadas = asig.unidades.filter { unidad ->
                    val clave = "${asig.nombre}::${unidad.titulo}"
                    revisionesUtp[clave]?.estado == "Publicado"
                }
                if (publicadas.isNotEmpty()) {
                    mapaPorNombre.getOrPut(asig.nombre) { mutableListOf() }.addAll(publicadas)
                }
            }

            asignaturasDb.forEach { asigDb ->
                if (!descripciones.containsKey(asigDb.nombre)) {
                    descripciones[asigDb.nombre] = asigDb.descripcion
                }
                val unidadesDb = unidadesPorAsignaturaDb[asigDb.idAsignatura].orEmpty()
                val publicadasDb = unidadesDb.filter { u ->
                    val clave = "${asigDb.nombre}::${u.titulo}"
                    revisionesUtp[clave]?.estado == "Publicado"
                }.map { u ->
                    val preguntasReales = ConversorPreguntasJson.desdeJson(u.preguntasJson)
                    UnidadEducativa(
                        titulo = u.titulo,
                        descripcion = u.descripcion.ifBlank { "Explora esta lección preparada por tu profesor." },
                        contenido = u.contenido,
                        preguntas = preguntasReales
                    )
                }
                if (publicadasDb.isNotEmpty()) {
                    val listaDestino = mapaPorNombre.getOrPut(asigDb.nombre) { mutableListOf() }
                    publicadasDb.forEach { nueva ->
                        if (listaDestino.none { it.titulo == nueva.titulo }) {
                            listaDestino.add(nueva)
                        }
                    }
                }
            }
        }

        mapaPorNombre.map { (nombre, lista) ->
            AsignaturaEducativa(
                nombre = nombre,
                descripcion = descripciones[nombre].orEmpty(),
                unidades = lista
            )
        }
    }

    val totalUnidadesDisponibles = catalogoUnificado.sumOf { it.unidades.size }
    val totalUnidadesCompletadas = catalogoUnificado.sumOf { asig ->
        asig.unidades.count { u -> clavesCompletadas.contains("${asig.nombre}::${u.titulo}") }
    }
    val progresoGeneral = if (totalUnidadesDisponibles > 0) {
        totalUnidadesCompletadas.toFloat() / totalUnidadesDisponibles.toFloat()
    } else {
        0f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (sinConexion) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFECB3))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudOff,
                        contentDescription = "Sin conexión",
                        tint = Color(0xFFE65100)
                    )
                    Text(
                        text = "Modo Sin Conexión: mostrando tus actividades descargadas.",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF5D4037)
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color(0xFF42A5F5), Color(0xFF7E57C2))
                        )
                    )
                    .padding(20.dp)
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f),
                        radius = 70.dp.toPx(),
                        center = Offset(size.width * 0.9f, size.height * 0.2f)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.22f),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.EmojiEvents,
                                    contentDescription = "Progreso",
                                    tint = Color(0xFFFFEE58),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Column {
                            Text(
                                text = "¡Hola, $nombreEstudiante!",
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "Tu avance general: ${(progresoGeneral * 100).toInt()}%",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFEE58)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { progresoGeneral },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            color = Color(0xFFFFEE58),
                            trackColor = Color.White.copy(alpha = 0.3f)
                        )
                        Text(
                            text = "$totalUnidadesCompletadas de $totalUnidadesDisponibles actividades completadas",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        }

        if (mensajeDescarga.isNotBlank()) {
            Text(
                text = mensajeDescarga,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }

        if (cargando) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        if (!cargando && catalogoUnificado.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.HourglassTop,
                        contentDescription = null,
                        tint = Color(0xFFFFA000),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (sinConexion) {
                            "No tienes recursos descargados para ver sin internet."
                        } else {
                            "¡Aún no hay misiones publicadas!"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = Color(0xFF5D4037),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            catalogoUnificado.forEach { asignatura ->
                var desplegado by remember { mutableStateOf(false) }
                val estilo = obtenerEstiloAsignatura(asignatura.nombre)

                val completadasAsig = asignatura.unidades.count { u ->
                    clavesCompletadas.contains("${asignatura.nombre}::${u.titulo}")
                }
                val progresoAsig = if (asignatura.unidades.isNotEmpty()) {
                    completadasAsig.toFloat() / asignatura.unidades.size.toFloat()
                } else {
                    0f
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    colors = CardDefaults.cardColors(containerColor = estilo.colorFondoSuave)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawCircle(
                                color = estilo.colorPrincipal.copy(alpha = 0.12f),
                                radius = 65.dp.toPx(),
                                center = Offset(size.width * 0.92f, 35.dp.toPx())
                            )
                        }

                        Column(Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { desplegado = !desplegado }
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = estilo.colorPrincipal,
                                    modifier = Modifier.size(60.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = estilo.icono,
                                            contentDescription = asignatura.nombre,
                                            tint = Color.White,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = estilo.insignia,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = estilo.colorPrincipal
                                    )
                                    Text(
                                        text = asignatura.nombre,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp,
                                        color = Color(0xFF263238)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { progresoAsig },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(6.dp)),
                                        color = estilo.colorPrincipal,
                                        trackColor = estilo.colorPrincipal.copy(alpha = 0.2f)
                                    )
                                    Text(
                                        text = "Avance: $completadasAsig/${asignatura.unidades.size} (${(progresoAsig * 100).toInt()}%)",
                                        fontSize = 12.sp,
                                        color = Color(0xFF546E7A)
                                    )
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = estilo.colorPrincipal.copy(alpha = 0.18f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (desplegado) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = null,
                                            tint = estilo.colorPrincipal
                                        )
                                    }
                                }
                            }

                            if (desplegado) {
                                Spacer(Modifier.height(10.dp))

                                asignatura.unidades.forEach { unidad ->
                                    val claveUnidad = "${asignatura.nombre}::${unidad.titulo}"
                                    val yaDescargada = clavesDescargadas.containsKey(claveUnidad)
                                    val yaCompletada = clavesCompletadas.contains(claveUnidad)
                                    val tieneContenido = unidad.contenido.isNotBlank()
                                    val tienePreguntas = unidad.preguntas.isNotEmpty()

                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 5.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White)
                                    ) {
                                        Column(Modifier.padding(14.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = unidad.titulo,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 17.sp,
                                                    color = Color(0xFF263238),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (yaCompletada) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = "Completada",
                                                        tint = Color(0xFF43A047)
                                                    )
                                                }
                                            }

                                            Spacer(Modifier.height(4.dp))

                                            Text(
                                                text = when {
                                                    tieneContenido && !tienePreguntas -> "Material de lectura"
                                                    tieneContenido && tienePreguntas -> "Lectura + ${unidad.preguntas.size} pregunta(s)"
                                                    tienePreguntas -> "Cuestionario (${unidad.preguntas.size} pregunta(s))"
                                                    else -> unidad.descripcion
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = estilo.colorPrincipal
                                            )

                                            Spacer(Modifier.height(4.dp))

                                            Text(
                                                text = unidad.descripcion,
                                                fontSize = 14.sp,
                                                color = Color(0xFF455A64)
                                            )

                                            Spacer(Modifier.height(10.dp))

                                            Button(
                                                onClick = {
                                                    unidadSeleccionada = asignatura.nombre to unidad
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = estilo.colorPrincipal
                                                )
                                            ) {
                                                Icon(
                                                    imageVector = if (tieneContenido && !tienePreguntas) {
                                                        Icons.AutoMirrored.Filled.MenuBook
                                                    } else {
                                                        Icons.Filled.PlayArrow
                                                    },
                                                    contentDescription = null
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = when {
                                                        tieneContenido && !tienePreguntas -> if (yaCompletada) "Ver contenido nuevamente" else "Ver contenido"
                                                        yaCompletada -> "Repetir actividad"
                                                        else -> "¡Jugar y aprender!"
                                                    },
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Spacer(Modifier.height(6.dp))

                                            OutlinedButton(
                                                onClick = {
                                                    AlmacenOfflineEstudiante.guardarUnidadOffline(
                                                        context = context,
                                                        asignatura = asignatura.nombre,
                                                        unidad = unidad
                                                    )
                                                    clavesDescargadas = AlmacenOfflineEstudiante.obtenerTodasDescargadas(context)
                                                    mensajeDescarga = "Actividad guardada para usar sin conexión: ${unidad.titulo}"
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (yaDescargada) Icons.Filled.CloudDone else Icons.Filled.CloudDownload,
                                                    contentDescription = null
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = if (yaDescargada) "Guardada sin conexión" else "Descargar para usar sin red",
                                                    fontSize = 13.sp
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
        }
    }
}

// -------------------------------------------------------------------
// VISTA DETALLE: LECTURA DE CONTENIDO Y/O CUESTIONARIO
// -------------------------------------------------------------------
@Composable
private fun VistaDetalleActividadInfantil(
    nombreAsignatura: String,
    unidad: UnidadEducativa,
    nombreEstudiante: String,
    onActividadCompletada: (String) -> Unit,
    onGuardarCalificacion: (CalificacionUnidad) -> Unit,
    onVolver: () -> Unit
) {
    val estilo = obtenerEstiloAsignatura(nombreAsignatura)
    val claveUnidad = "$nombreAsignatura::${unidad.titulo}"

    val tieneContenido = unidad.contenido.isNotBlank()
    val tienePreguntas = unidad.preguntas.isNotEmpty()

    var mostrandoCuestionario by remember(unidad) {
        mutableStateOf(!tieneContenido && tienePreguntas)
    }
    var vistoAutomaticamente by remember(unidad) { mutableStateOf(false) }

    // Marca automáticamente como visto al abrir una unidad de solo contenido
    LaunchedEffect(unidad, tieneContenido, tienePreguntas) {
        if (tieneContenido && !tienePreguntas) {
            vistoAutomaticamente = true
            onActividadCompletada(claveUnidad)
        }
    }

    val respuestasSeleccionadas = remember(unidad) { mutableStateMapOf<Int, Int>() }
    var evaluado by remember(unidad) { mutableStateOf(false) }

    val totalPreguntas = unidad.preguntas.size
    val todasRespondidas = respuestasSeleccionadas.size == totalPreguntas && totalPreguntas > 0

    val correctas = remember(evaluado, respuestasSeleccionadas.toMap()) {
        unidad.preguntas.mapIndexed { index, pregunta ->
            if (respuestasSeleccionadas[index] == pregunta.indiceCorrecto) 1 else 0
        }.sum()
    }
    val notaFinal = remember(correctas, totalPreguntas) {
        calcularNotaChilena(correctas, totalPreguntas)
    }
    val aprobado = notaFinal >= 4.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onVolver) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver",
                    tint = estilo.colorPrincipal
                )
            }
            Column {
                Text(
                    text = nombreAsignatura,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = estilo.colorPrincipal
                )
                Text(
                    text = unidad.titulo,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // =========================================================
        // VISTA SOLO LECTURA DE CONTENIDO EDUCATIVO
        // =========================================================
        if (!mostrandoCuestionario && tieneContenido) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = estilo.colorFondoSuave)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "📖 Contenido de la unidad",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = estilo.colorPrincipal
                    )

                    if (unidad.descripcion.isNotBlank()) {
                        Text(
                            text = unidad.descripcion,
                            fontSize = 14.sp,
                            color = Color(0xFF455A64)
                        )
                    }

                    HorizontalDivider()

                    Text(
                        text = unidad.contenido,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = Color(0xFF263238)
                    )
                }
            }

            if (tienePreguntas) {
                Button(
                    onClick = { mostrandoCuestionario = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = estilo.colorPrincipal)
                ) {
                    Text("Ir al cuestionario (${unidad.preguntas.size} preguntas)")
                }
            } else if (vistoAutomaticamente) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32)
                        )
                        Text(
                            text = "¡Listo, $nombreEstudiante! Este contenido quedó marcado como visto.",
                            color = Color(0xFF2E7D32),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onVolver,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Volver a asignaturas")
            }
            return
        }

        // =========================================================
        // VISTA DE CUESTIONARIO CON CALIFICACIÓN AUTOMÁTICA
        // =========================================================
        if (tienePreguntas) {
            if (tieneContenido) {
                OutlinedButton(
                    onClick = { mostrandoCuestionario = false },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Volver a leer el contenido")
                }
            }

            unidad.preguntas.forEachIndexed { idxPregunta, pregunta ->
                val seleccionada = respuestasSeleccionadas[idxPregunta]
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Pregunta ${idxPregunta + 1}: ${pregunta.enunciado}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF263238)
                        )

                        pregunta.opciones.forEachIndexed { idxOpcion, textoOpcion ->
                            val esElegida = seleccionada == idxOpcion
                            val esCorrecta = idxOpcion == pregunta.indiceCorrecto
                            val fondoOpcion = when {
                                evaluado && esCorrecta -> Color(0xFFC8E6C9)
                                evaluado && esElegida && !esCorrecta -> Color(0xFFFFCDD2)
                                esElegida -> estilo.colorPrincipal.copy(alpha = 0.16f)
                                else -> Color(0xFFF5F7FA)
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(fondoOpcion)
                                    .clickable(enabled = !evaluado) {
                                        respuestasSeleccionadas[idxPregunta] = idxOpcion
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = esElegida,
                                    onClick = if (!evaluado) {
                                        { respuestasSeleccionadas[idxPregunta] = idxOpcion }
                                    } else null
                                )
                                Text(
                                    text = textoOpcion,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (evaluado && pregunta.explicacion.isNotBlank()) {
                            Text(
                                text = "💡 ${pregunta.explicacion}",
                                fontSize = 12.sp,
                                color = Color(0xFF455A64)
                            )
                        }
                    }
                }
            }

            if (!evaluado) {
                Button(
                    onClick = {
                        evaluado = true
                        onActividadCompletada(claveUnidad)
                        val fechaHoy = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                            .format(Date())
                        onGuardarCalificacion(
                            CalificacionUnidad(
                                estudianteNombre = nombreEstudiante,
                                asignatura = nombreAsignatura,
                                unidadTitulo = unidad.titulo,
                                correctas = correctas,
                                totalPreguntas = totalPreguntas,
                                nota = notaFinal,
                                aprobado = aprobado,
                                fecha = fechaHoy,
                                sincronizado = false
                            )
                        )
                    },
                    enabled = todasRespondidas,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = estilo.colorPrincipal)
                ) {
                    Text(
                        if (todasRespondidas) {
                            "Enviar y ver mi nota"
                        } else {
                            "Responde todas las preguntas (${respuestasSeleccionadas.size}/$totalPreguntas)"
                        }
                    )
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (aprobado) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Nota: ${String.format(Locale.US, "%.1f", notaFinal)}",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (aprobado) Color(0xFF2E7D32) else Color(0xFFC62828)
                        )
                        Text(
                            text = "Correctas: $correctas de $totalPreguntas • ${if (aprobado) "Aprobado" else "Por reforzar"}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onVolver,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = estilo.colorPrincipal)
                        ) {
                            Text("Volver a asignaturas")
                        }
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Esta unidad aún no tiene contenido ni preguntas cargadas.",
                        fontWeight = FontWeight.Medium
                    )
                    OutlinedButton(
                        onClick = onVolver,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Volver")
                    }
                }
            }
        }
    }
}