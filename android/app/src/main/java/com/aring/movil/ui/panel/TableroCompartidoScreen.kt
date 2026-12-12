package com.aring.movil.ui.panel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aring.movil.data.ApiService
import com.aring.movil.data.TableroCompartido
import com.aring.movil.ui.theme.FondoGris
import com.aring.movil.ui.theme.TextoGris
import com.aring.movil.ui.theme.TextoOscuro
import com.aring.movil.ui.theme.Violeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun TableroCompartidoScreen(
    tareaId: Int,
    tablero: TableroCompartido,
    onVolver: () -> Unit
) {
    var datos by remember(tareaId, tablero.id) { mutableStateOf<JSONObject?>(null) }
    var error by remember(tareaId, tablero.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(tareaId, tablero.id) {
        runCatching { ApiService.detalleTablero(tareaId, tablero.id) }
            .onSuccess { datos = it }
            .onFailure { error = it.message ?: "No se pudo cargar el tablero." }
    }

    Column(
        Modifier.fillMaxSize().background(FondoGris).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        TextButton(onClick = onVolver) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Violeta)
            Text("Volver a los tableros", color = Violeta, modifier = Modifier.padding(start = 8.dp))
        }
        Text(tablero.descripcion, color = TextoOscuro, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Vista de solo lectura · ${tablero.tecnicoNombre}", color = TextoGris, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        datos?.let { detalle ->
            Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Fila("Ubicación", detalle.optString("ubicacion"))
                    Fila("Piso", detalle.optString("nivel"))
                    Fila("Tipo de tablero", detalle.optString("tipoTablero"))
                    detalle.optString("tamanioTablero").takeIf { it.isNotBlank() && it != "null" }
                        ?.let { Fila("Tamaño", it) }
                    Fila("Realizado por", tablero.tecnicoNombre)
                }
            }
            Spacer(Modifier.height(12.dp))
            val mediciones = detalle.optJSONArray("mediciones")
            if (mediciones != null && mediciones.length() > 0) {
                TituloSeccion("Variables medidas")
                for (i in 0 until mediciones.length()) {
                    val item = mediciones.optJSONObject(i) ?: continue
                    Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Fila(item.optString("label"), "${item.optString("valor")} ${item.optString("unit")}")
                            FotoBase64(item.optString("fotoBase64").takeUnless { it == "null" })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            val checklist = detalle.optJSONArray("checklist")
            if (checklist != null && checklist.length() > 0) {
                TituloSeccion("Checklist")
                for (i in 0 until checklist.length()) {
                    val item = checklist.optJSONObject(i) ?: continue
                    Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Fila(item.optString("label"), item.optString("status").ifBlank { "—" })
                            FotoBase64(item.optString("fotoBase64").takeUnless { it == "null" })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            val imagenes = detalle.optJSONArray("imagenes")
            if (imagenes != null && imagenes.length() > 0) {
                TituloSeccion("Evidencias fotográficas")
                for (i in 0 until imagenes.length()) {
                    val item = imagenes.optJSONObject(i) ?: continue
                    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        Text("${item.optString("categoria")} · ${item.optInt("indice")}", color = TextoOscuro, fontWeight = FontWeight.SemiBold)
                        FotoBase64(item.optString("base64").takeUnless { it == "null" })
                    }
                }
            }
            val observaciones = detalle.optJSONArray("observaciones")
            if (observaciones != null && observaciones.length() > 0) {
                TituloSeccion("Observaciones")
                Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        for (i in 0 until observaciones.length()) {
                            Text("• ${observaciones.optString(i)}", color = TextoOscuro, modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
            }
        } ?: if (error != null) {
            Text(error.orEmpty(), color = TextoGris, modifier = Modifier.padding(16.dp))
        } else {
            Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(color = Violeta)
            }
        }
    }
}

@Composable
private fun Fila(titulo: String, valor: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, modifier = Modifier.weight(1f), color = TextoGris, fontSize = 13.sp)
        Text(valor, modifier = Modifier.weight(1.25f), color = TextoOscuro, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TituloSeccion(texto: String) {
    Text(texto, modifier = Modifier.padding(vertical = 10.dp), color = TextoOscuro, fontSize = 17.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun FotoBase64(texto: String?) {
    if (texto.isNullOrBlank()) return
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = texto) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Base64.decode(texto, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = "Evidencia fotográfica",
            modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).padding(top = 10.dp).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Fit
        )
    }
}
