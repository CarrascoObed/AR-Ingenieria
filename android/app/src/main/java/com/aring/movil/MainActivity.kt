package com.aring.movil

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.work.WorkManager
import com.aring.movil.data.Prefs
import com.aring.movil.data.OfflineSync
import com.aring.movil.data.OfflineTaskCache
import com.aring.movil.data.ApiService
import com.aring.movil.data.panel.TableroDraftStore
import com.aring.movil.ui.theme.ARIngMovilTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(applicationContext)
        // Restaura el token antes de componer la pantalla que carga las tareas.
        ApiService.token = Prefs.leerTokenTecnico()
        OfflineSync.initWithContext(applicationContext)
        OfflineSync.reintentarPendientes(applicationContext)
        OfflineTaskCache.init(applicationContext)
        TableroDraftStore.init(applicationContext)
        // Cancela el refresco periódico creado por versiones anteriores de la app.
        WorkManager.getInstance(applicationContext).cancelUniqueWork("aring-refresco-tecnico")
        setContent {
            ARIngMovilTheme {
                App()
            }
        }
    }
}
