package com.aring.movil.ui.panel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aring.movil.data.Repositorio
import com.aring.movil.data.Tecnico
import com.aring.movil.data.OfflineSync
import com.aring.movil.data.panel.MonofasicoState
import com.aring.movil.data.panel.TableroDraftStore
import com.aring.movil.data.panel.TableroRepository
import com.aring.movil.data.panel.TrifasicoState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface EstadoEnvio {
    data object Inactivo : EstadoEnvio
    data object Enviando : EstadoEnvio
    data object Exito : EstadoEnvio
    data class Error(val mensaje: String) : EstadoEnvio
}

class RegistroTableroViewModel : ViewModel() {

    var estado by mutableStateOf<EstadoEnvio>(EstadoEnvio.Inactivo)
        private set

    fun reiniciar() {
        estado = EstadoEnvio.Inactivo
    }

    fun enviarTrifasico(tareaId: Int, tecnico: Tecnico, st: TrifasicoState) {
        if (estado is EstadoEnvio.Enviando) return
        ejecutarGuardadoLocal(tareaId, tecnico) {
            TableroDraftStore.guardarTrifasico(tareaId, st.copy(finished = true), st.inspectionId)
            TableroRepository.buildTrifasico(tareaId, tecnico.id, st.copy(finished = true))
        }
    }

    fun enviarMonofasico(tareaId: Int, tecnico: Tecnico, st: MonofasicoState) {
        if (estado is EstadoEnvio.Enviando) return
        ejecutarGuardadoLocal(tareaId, tecnico) {
            TableroDraftStore.guardarMonofasico(tareaId, st.copy(finished = true), st.inspectionId)
            TableroRepository.buildMonofasico(tareaId, tecnico.id, st.copy(finished = true))
        }
    }

    private fun ejecutarGuardadoLocal(tareaId: Int, tecnico: Tecnico, guardar: () -> org.json.JSONObject) {
        viewModelScope.launch {
            estado = EstadoEnvio.Enviando
            try {
                val reporte = withContext(Dispatchers.IO) { guardar() }
                OfflineSync.guardarInforme(tareaId, tecnico, reporte, deferUntilFinalization = false)
                Repositorio.registrarTableroEnDispositivo(tareaId)
                estado = EstadoEnvio.Exito
            } catch (e: Exception) {
                estado = EstadoEnvio.Error(e.message ?: "Error al guardar el informe en el teléfono.")
            }
        }
    }
}
