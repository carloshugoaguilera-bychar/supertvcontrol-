package com.claudia.controltv

import android.content.Context
import java.util.Locale

/**
 * Orden en que se prueban los codigos de "Todas las marcas": primero las marcas mas vendidas.
 * No cambia los numeros de codigo. El orden es aproximado (ventas 2025) y para cajas es estimado.
 */
object Popular {
    private val TV = listOf(
        "Samsung", "TCL", "Hisense", "LG", "Xiaomi", "Vizio", "Sony", "Philips", "Panasonic",
        "Sharp", "Toshiba", "BGH", "AOC", "Noblex", "Sanyo", "JVC"
    )
    private val AC = listOf(
        "Midea", "GREE", "Haier", "Hisense", "TCL", "LG", "Samsung", "Daikin", "Panasonic", "Carrier", "York"
    )
    private val BOX_LATAM = listOf("Xiaomi", "DIRECTV", "Huawei", "ARRIS", "Claro", "Humax", "Mecool", "Amazon", "Roku")
    private val BOX_OTHER = listOf("Amazon", "Roku", "Xiaomi", "onn", "Comcast", "SkyQ", "ARRIS", "Humax")
    private val LATAM = setOf("BO", "AR", "BR", "CL", "CO", "EC", "MX", "PE", "PY", "UY", "VE", "CR", "GT", "HN", "NI", "PA", "SV", "DO")

    private fun brands(dir: String): List<String> = when (dir) {
        "ac/" -> AC
        "box/" -> if (Locale.getDefault().country in LATAM) BOX_LATAM else BOX_OTHER
        else -> TV
    }

    /** Ordena por la primera marca popular que use la misma senal de prueba (un codigo de cada marca por vuelta). */
    suspend fun order(ctx: Context, profiles: List<Profile>, dir: String, keys: (Profile) -> List<String>): List<Profile> {
        return try {
            val index = Library.index(ctx, dir = dir)
            val lists = brands(dir).mapNotNull { name ->
                val b = index.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return@mapNotNull null
                try {
                    Library.brand(ctx, b, dir = dir).profiles
                } catch (e: Exception) {
                    null
                }
            }
            val rank = HashMap<String, Int>()
            var next = 0
            for (turn in 0 until (lists.maxOfOrNull { it.size } ?: 0)) {
                for (list in lists) {
                    val p = list.getOrNull(turn) ?: continue
                    for (k in keys(p)) {
                        val sig = p.buttons[k]?.key ?: continue
                        if (sig !in rank) rank[sig] = next++
                    }
                }
            }
            profiles.sortedBy { p -> keys(p).mapNotNull { rank[p.buttons[it]?.key] }.minOrNull() ?: Int.MAX_VALUE }
        } catch (e: Exception) {
            profiles
        }
    }
}
