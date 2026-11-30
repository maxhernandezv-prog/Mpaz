package com.duoc.mpazpro.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duoc.mpazpro.PreguntaEducativa
import org.json.JSONArray
import org.json.JSONObject

data class PreguntaBorrador(
    val enunciado: String = "",
    val opciones: List<String> = listOf("", "", ""),
    val indiceCorrecto: Int = 0,
    val explicacion: String = ""
)

object ConversorPreguntasJson {

    fun aJson(preguntas: List<PreguntaBorrador>): String {
        val array = JSONArray()
        preguntas.forEach { p ->
            if (p.enunciado.isNotBlank()) {
                val obj = JSONObject().apply {
                    put("enunciado", p.enunciado.trim())
                    put("indiceCorrecto", p.indiceCorrecto.coerceIn(0, (p.opciones.size - 1).coerceAtLeast(0)))
                    put("explicacion", p.explicacion.trim())
                    val arrOp = JSONArray()
                    p.opciones.forEach { op -> arrOp.put(op.trim()) }
                    put("opciones", arrOp)
                }
                array.put(obj)
            }
        }
        return array.toString()
    }

    fun desdeJson(json: String): List<PreguntaEducativa> {
        if (json.isBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            val lista = mutableListOf<PreguntaEducativa>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val arrOp = obj.optJSONArray("opciones") ?: JSONArray()
                val opciones = mutableListOf<String>()
                for (j in 0 until arrOp.length()) {
                    val texto = arrOp.optString(j)
                    if (texto.isNotBlank()) opciones.add(texto)
                }
                if (opciones.size >= 2) {
                    lista.add(
                        PreguntaEducativa(
                            enunciado = obj.optString("enunciado"),
                            opciones = opciones,
                            indiceCorrecto = obj.optInt("indiceCorrecto", 0).coerceIn(0, opciones.size - 1),
                            explicacion = obj.optString("explicacion")
                        )
                    )
                }
            }
            lista
        } catch (_: Exception) {
            emptyList()
        }
    }
}

@Composable
fun ConstructorCuestionarioAlternativas(
    preguntas: MutableList<PreguntaBorrador>
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Preguntas de alternativas (${preguntas.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            TextButton(
                onClick = { preguntas.add(PreguntaBorrador()) }
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Agregar pregunta")
            }
        }

        preguntas.forEachIndexed { idxPregunta, pregunta ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pregunta ${idxPregunta + 1}",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (preguntas.size > 1) {
                            IconButton(
                                onClick = { preguntas.removeAt(idxPregunta) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Eliminar pregunta",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = pregunta.enunciado,
                        onValueChange = { nuevoTexto ->
                            preguntas[idxPregunta] = pregunta.copy(enunciado = nuevoTexto)
                        },
                        label = { Text("Enunciado de la pregunta") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )

                    Text(
                        text = "Alternativas (marca el círculo de la correcta):",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    pregunta.opciones.forEachIndexed { idxOpcion, textoOpcion ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            RadioButton(
                                selected = pregunta.indiceCorrecto == idxOpcion,
                                onClick = {
                                    preguntas[idxPregunta] = pregunta.copy(indiceCorrecto = idxOpcion)
                                }
                            )

                            OutlinedTextField(
                                value = textoOpcion,
                                onValueChange = { nuevoOp ->
                                    val nuevasOpciones = pregunta.opciones.toMutableList()
                                    nuevasOpciones[idxOpcion] = nuevoOp
                                    preguntas[idxPregunta] = pregunta.copy(opciones = nuevasOpciones)
                                },
                                label = { Text("Opción ${('A' + idxOpcion)}") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )

                            if (pregunta.opciones.size > 2) {
                                IconButton(
                                    onClick = {
                                        val nuevasOpciones = pregunta.opciones.toMutableList()
                                        nuevasOpciones.removeAt(idxOpcion)
                                        val nuevoCorrecto = when {
                                            pregunta.indiceCorrecto == idxOpcion -> 0
                                            pregunta.indiceCorrecto > idxOpcion -> pregunta.indiceCorrecto - 1
                                            else -> pregunta.indiceCorrecto
                                        }
                                        preguntas[idxPregunta] = pregunta.copy(
                                            opciones = nuevasOpciones,
                                            indiceCorrecto = nuevoCorrecto
                                        )
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Quitar alternativa",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (pregunta.opciones.size < 5) {
                        TextButton(
                            onClick = {
                                val nuevasOpciones = pregunta.opciones + ""
                                preguntas[idxPregunta] = pregunta.copy(opciones = nuevasOpciones)
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text("+ Añadir alternativa", fontSize = 12.sp)
                        }
                    }

                    OutlinedTextField(
                        value = pregunta.explicacion,
                        onValueChange = { nuevaExp ->
                            preguntas[idxPregunta] = pregunta.copy(explicacion = nuevaExp)
                        },
                        label = { Text("Retroalimentación / Explicación (opcional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }
    }
}