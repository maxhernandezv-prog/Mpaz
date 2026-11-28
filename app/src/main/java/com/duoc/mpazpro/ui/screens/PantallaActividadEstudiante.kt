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
import com.duoc.mpazpro.data.MpazDatabase
import com.duoc.mpazpro.data.RevisionUtp
import com.duoc.mpazpro.data.Unidad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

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

@Composable
fun PantallaActividadEstudiante(
    asignaturas: List<AsignaturaEducativa>
) {
    val context = LocalContext.current
    val db = remember(context) { MpazDatabase.obtenerInstancia(context) }
    val revisionDao = remember(db) { db.revisionUtpDao() }
    val asignaturaDao = remember(db) { db.asignaturaDao() }
    val unidadDao = remember(db) { db.unidadDao() }

    val asignaturasDb by asignaturaDao.obtenerTodas().collectAsState(initial = emptyList())
    val unidadesPorAsignaturaDb = remember { mutableStateMapOf<Long, List<Unidad>>() }
    val revisionesUtp = remember { mutableStateMapOf<String, RevisionUtp>() }

    // Estados reactivos para progreso y descargas offline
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
            onActividadCompletada = { claveCompletada ->
                AlmacenOfflineEstudiante.marcarUnidadCompletada(context, claveCompletada)
                clavesCompletadas = AlmacenOfflineEstudiante.obtenerClavesCompletadas(context)
            },
            onVolver = { unidadSeleccionada = null }
        )
        return
    }

    // Unificamos material publicado + material descargado offline (disponible incluso sin red)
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
            // Si no hay internet, cargamos directamente los recursos descargados
            clavesDescargadas.values.forEach { (nombreAsig, unidad) ->
                val lista = mapaPorNombre.getOrPut(nombreAsig) { mutableListOf() }
                if (lista.none { it.titulo == unidad.titulo }) {
                    lista.add(unidad)
                }
            }
        } else {
            // 1. Material inicial publicado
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

            // 2. Material nuevo creado en BD y publicado
            asignaturasDb.forEach { asigDb ->
                if (!descripciones.containsKey(asigDb.nombre)) {
                    descripciones[asigDb.nombre] = asigDb.descripcion
                }
                val unidadesDb = unidadesPorAsignaturaDb[asigDb.idAsignatura].orEmpty()
                val publicadasDb = unidadesDb.filter { u ->
                    val clave = "${asigDb.nombre}::${u.titulo}"
                    revisionesUtp[clave]?.estado == "Publicado"
                }.map { u ->
                    UnidadEducativa(
                        titulo = u.titulo,
                        descripcion = u.descripcion.ifBlank { "Explora esta lección preparada por tu profesor." },
                        contenido = u.contenido,
                        preguntas = listOf(
                            PreguntaEducativa(
                                enunciado = "¿Leíste y comprendiste el tema '${u.titulo}'?",
                                opciones = listOf(
                                    "¡Sí, lo entendí muy bien!",
                                    "Quiero repasarlo un poco más"
                                ),
                                indiceCorrecto = 0,
                                explicacion = "¡Excelente trabajo! Tu docente revisará tu participación."
                            )
                        )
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

    // Cálculo de progreso general del estudiante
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
        // Indicador de modo offline cuando no hay internet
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

        // Banner ilustrado con BARRA DE AVANCE GENERAL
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
                                text = "¡Hola, Explorador!",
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

                    // Barra de avance global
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
                                    // Barra de avance individual por asignatura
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
                                                text = unidad.descripcion,
                                                fontSize = 14.sp,
                                                color = Color(0xFF455A64)
                                            )

                                            Spacer(Modifier.height(10.dp))

                                            // Botón principal para iniciar la actividad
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
                                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = if (yaCompletada) "Repetir actividad" else "¡Jugar y aprender!",
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Spacer(Modifier.height(6.dp))

                                            // Botón para descargar recurso offline
                                            OutlinedButton(
                                                onClick = {
                                                    AlmacenOfflineEstudiante.guardarUnidadOffline(
                                                        context = context,
                                                        asignatura = asignatura.nombre,
                                                        unidad = unidad
                                                    )
                                                    clavesDescargadas =
                                                        AlmacenOfflineEstudiante.obtenerTodasDescargadas(context)
                                                    mensajeDescarga = "✓ '${unidad.titulo}' guardada para ver sin internet."
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (yaDescargada) {
                                                        Icons.Filled.CloudDone
                                                    } else {
                                                        Icons.Filled.CloudDownload
                                                    },
                                                    contentDescription = null,
                                                    tint = if (yaDescargada) Color(0xFF2E7D32) else estilo.colorPrincipal
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = if (yaDescargada) {
                                                        "Disponible sin internet"
                                                    } else {
                                                        "Descargar para ver sin conexión"
                                                    },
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

@Composable
private fun VistaDetalleActividadInfantil(
    nombreAsignatura: String,
    unidad: UnidadEducativa,
    onActividadCompletada: (String) -> Unit,
    onVolver: () -> Unit
) {
    val estilo = remember(nombreAsignatura) { obtenerEstiloAsignatura(nombreAsignatura) }

    var leyendoContenido by remember { mutableStateOf(unidad.contenido.isNotBlank()) }
    var preguntaActual by remember { mutableIntStateOf(0) }
    var opcionSeleccionada by remember { mutableStateOf<Int?>(null) }
    var respondido by remember { mutableStateOf(false) }
    var actividadFinalizada by remember { mutableStateOf(false) }

    val preguntas = unidad.preguntas
    val pregunta = preguntas.getOrNull(preguntaActual)

    if (actividadFinalizada) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = estilo.colorFondoSuave,
                modifier = Modifier.size(100.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Completado",
                        modifier = Modifier.size(64.dp),
                        tint = Color(0xFF43A047)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "¡Misión Completada!",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                color = Color(0xFF263238)
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = unidad.titulo,
                fontSize = 18.sp,
                color = estilo.colorPrincipal,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(20.dp))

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
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Calificación",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF6D4C41)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "La nota aún no está disponible",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFE65100),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tu avance quedó guardado. Tu profesor revisará tus respuestas pronto.",
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        color = Color(0xFF5D4037)
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            Button(
                onClick = onVolver,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = estilo.colorPrincipal)
            ) {
                Text("Volver a mis materias", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OutlinedButton(
            onClick = onVolver,
            modifier = Modifier.align(Alignment.Start),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Volver a materias")
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = estilo.colorFondoSuave)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = estilo.colorPrincipal,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = estilo.icono,
                            contentDescription = null,
                            tint = Color.White
                        )
                    }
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
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF263238)
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (leyendoContenido && unidad.contenido.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "📚 Leamos juntos:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = estilo.colorPrincipal
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = unidad.contenido,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = Color(0xFF37474F)
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = { leyendoContenido = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = estilo.colorPrincipal)
                    ) {
                        Text("¡Listo! Ir a las preguntas", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            return
        }

        if (pregunta != null) {
            val progresoEvaluacion = (preguntaActual + 1).toFloat() / preguntas.size.toFloat()

            Text(
                text = "Pregunta ${preguntaActual + 1} de ${preguntas.size}",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = estilo.colorPrincipal
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progresoEvaluacion },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = estilo.colorPrincipal,
                trackColor = estilo.colorPrincipal.copy(alpha = 0.2f)
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = pregunta.enunciado,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            pregunta.opciones.forEachIndexed { index, opcion ->
                val esCorrecta = index == pregunta.indiceCorrecto
                val colorBoton = when {
                    !respondido -> estilo.colorPrincipal
                    index == opcionSeleccionada && esCorrecta -> Color(0xFF43A047)
                    index == opcionSeleccionada && !esCorrecta -> Color(0xFFE53935)
                    else -> estilo.colorPrincipal.copy(alpha = 0.6f)
                }

                Button(
                    onClick = {
                        if (!respondido) {
                            opcionSeleccionada = index
                            respondido = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colorBoton),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = opcion,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }

            if (respondido) {
                Spacer(Modifier.height(12.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = estilo.colorFondoSuave)
                ) {
                    Text(
                        text = pregunta.explicacion,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(14.dp),
                        color = Color(0xFF263238)
                    )
                }

                Spacer(Modifier.height(14.dp))

                Button(
                    onClick = {
                        if (preguntaActual < preguntas.size - 1) {
                            preguntaActual++
                            opcionSeleccionada = null
                            respondido = false
                        } else {
                            onActividadCompletada("$nombreAsignatura::${unidad.titulo}")
                            actividadFinalizada = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = estilo.colorPrincipal)
                ) {
                    Text(
                        text = if (preguntaActual < preguntas.size - 1) "Siguiente pregunta →" else "¡Terminar actividad!",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}