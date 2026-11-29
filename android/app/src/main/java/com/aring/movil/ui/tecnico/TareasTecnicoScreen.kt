package com.aring.movil.ui.tecnico

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aring.movil.data.Repositorio
import com.aring.movil.data.Prefs
import com.aring.movil.data.Tarea
import com.aring.movil.data.Tecnico
import com.aring.movil.ui.components.ChipEstado
import com.aring.movil.ui.components.ConfirmarDialog
import com.aring.movil.ui.components.BannerError
import com.aring.movil.ui.components.Tarjeta
import com.aring.movil.ui.components.Vacio
import com.aring.movil.ui.theme.TextoGris
import com.aring.movil.ui.theme.TextoOscuro
import com.aring.movil.ui.theme.Violeta

@Composable
fun TareasTecnicoScreen(
    tecnico: Tecnico,
    onAbrirTarea: (Tarea) -> Unit,
    errorCarga: String = "",
    actualizando: Boolean = false,
    onActualizar: () -> Unit = {},
) {
    var ocultasFinalizadas by remember(tecnico.id) {
        mutableStateOf(Prefs.leerOcultasFinalizadas().mapNotNull { it.toIntOrNull() }.toSet())
    }
    var confirmarLimpieza by remember { mutableStateOf(false) }
    val tareas = Repositorio.tareasDeTecnico(tecnico.id)
    val todasFinalizadas = Repositorio.finalizadasDeTecnico(tecnico.id)
    val finalizadas = todasFinalizadas.filterNot { it.id in ocultasFinalizadas }
    val hayHistorial = finalizadas.isNotEmpty()

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
            Text(
                "Tareas",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextoOscuro
            )
            IconButton(
                onClick = onActualizar,
                enabled = !actualizando,
                modifier = Modifier.align(androidx.compose.ui.Alignment.CenterEnd)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar tareas", tint = Violeta)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Entra a una tarea para iniciarla o retomarla.",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = TextoGris,
            fontSize = 14.sp
        )
        Spacer(Modifier.height(12.dp))
        BannerError(errorCarga)
        if (errorCarga.isNotBlank()) Spacer(Modifier.height(8.dp))

        if (tareas.isEmpty() && !hayHistorial) {
            Vacio(
                if (todasFinalizadas.isNotEmpty()) {
                    "No hay tareas activas. Las finalizadas se ocultaron de esta lista y siguen guardadas en el servidor."
                } else {
                    "No tienes tareas asignadas."
                }
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(tareas, key = { it.id }) { t ->
                    TarjetaTareaTecnico(tarea = t, onAbrir = onAbrirTarea)
                }
                if (hayHistorial) {
                    item(key = "historial") {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Text(
                                "Tareas finalizadas",
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TextoOscuro
                            )
                            IconButton(onClick = { confirmarLimpieza = true }) {
                                Icon(
                                    Icons.Rounded.DeleteSweep,
                                    contentDescription = "Limpiar lista de tareas finalizadas",
                                    tint = Violeta
                                )
                            }
                        }
                        Text(
                            "Historial de tareas completadas; sus informes están en el panel web.",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            color = TextoGris,
                            fontSize = 12.sp
                        )
                    }
                    items(finalizadas, key = { "finalizada-" + it.id }) { t ->
                        TarjetaTareaTecnico(tarea = t, onAbrir = onAbrirTarea)
                    }
                }
            }
        }
    }

    if (confirmarLimpieza) {
        ConfirmarDialog(
            titulo = "Limpiar tareas finalizadas",
            mensaje = "Se ocultarán de esta aplicación las tareas finalizadas que aparecen en la lista. No se borrarán del servidor ni sus informes o evidencias.",
            confirmarTexto = "Limpiar lista",
            onConfirmar = {
                val idsOcultos = ocultasFinalizadas + todasFinalizadas.map { it.id }
                Prefs.guardarOcultasFinalizadas(idsOcultos.toList())
                ocultasFinalizadas = idsOcultos
                confirmarLimpieza = false
            },
            onCancelar = { confirmarLimpieza = false }
        )
    }
}

@Composable
private fun TarjetaTareaTecnico(
    tarea: Tarea,
    onAbrir: (Tarea) -> Unit,
) {
    Tarjeta(
        Modifier.clickable { onAbrir(tarea) }
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text(
                tarea.codigo,
                color = Violeta,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                ChipEstado(tarea.estado)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            tarea.nombreRecinto,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = TextoOscuro
        )
        Spacer(Modifier.height(4.dp))
        Text(
            tarea.direccion,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = TextoGris,
            fontSize = 13.5.sp
        )
    }
}
