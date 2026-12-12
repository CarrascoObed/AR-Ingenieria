package com.aring.movil.data.panel

/**
 * Configuración EXCLUSIVA del tablero trifásico.
 * No debe utilizarse en el flujo monofásico.
 */
object TrifasicoConfig {

    const val TYPE = "TRIFASICO"

    val variables: List<VariableDef> = listOf(
        VariableDef("tri_corriente1", "Corriente I (1)", "Amp"),
        VariableDef("tri_corriente2", "Corriente I (2)", "Amp"),
        VariableDef("tri_corriente3", "Corriente I (3)", "Amp"),
        VariableDef("tri_vf1f2", "Voltaje F1 - F2", "Volt"),
        VariableDef("tri_vf1f3", "Voltaje F1 - F3", "Volt"),
        VariableDef("tri_vf2f3", "Voltaje F2 - F3", "Volt"),
        VariableDef("tri_vf1n", "Voltaje F1 - N", "Volt"),
        VariableDef("tri_vf2n", "Voltaje F2 - N", "Volt"),
        VariableDef("tri_vf3n", "Voltaje F3 - N", "Volt"),
        VariableDef("tri_vnt", "Voltaje N - T", "Volt"),
        VariableDef("tri_temp", "Temperatura", "°C")
    )

    val checklist: List<ChecklistDef> = listOf(
        ChecklistDef("tri_c1", "Chasis del tablero"),
        ChecklistDef("tri_c2", "Estado de pomeles"),
        ChecklistDef("tri_c28", "Estado de chapas"),
        ChecklistDef("tri_c3", "Aterrizado de tapas y contratapas"),
        ChecklistDef("tri_c4", "Luces piloto"),
        ChecklistDef("tri_c5", "Relé de factor de potencia"),
        ChecklistDef("tri_c6", "Medidor de consumo"),
        ChecklistDef("tri_c7", "Foco de iluminación"),
        ChecklistDef("tri_c8", "Caja moldeada"),
        ChecklistDef("tri_c9", "Automático"),
        ChecklistDef("tri_c10", "Diferencial"),
        ChecklistDef("tri_c11", "Portafusibles"),
        ChecklistDef("tri_c12", "Barra de distribución"),
        ChecklistDef("tri_c13", "Barra de tierra"),
        ChecklistDef("tri_c14", "Barra de servicio"),
        ChecklistDef("tri_c15", "Orden del conexionado"),
        ChecklistDef("tri_c16", "Conductores (estructura y temperatura)"),
        ChecklistDef("tri_c17", "Terminales y conexiones"),
        ChecklistDef("tri_c18", "Borneras"),
        ChecklistDef("tri_c19", "Bandejas eléctricas"),
        ChecklistDef("tri_c20", "Acrílicos protectores"),
        ChecklistDef("tri_c21", "Rotulado"),
        ChecklistDef("tri_c22", "Condensadores"),
        ChecklistDef("tri_c23", "Contactores"),
        ChecklistDef("tri_c24", "Termostato"),
        ChecklistDef("tri_c25", "Ventiladores"),
        ChecklistDef("tri_c26", "Reloj horario"),
        ChecklistDef("tri_c27", "Termografía")
    )
}
