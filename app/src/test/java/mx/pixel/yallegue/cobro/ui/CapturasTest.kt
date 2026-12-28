package mx.pixel.yallegue.cobro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import mx.pixel.yallegue.proto.v1.ClaveCobro
import mx.pixel.yallegue.proto.v1.SemanaCobro
import org.junit.Rule
import org.junit.Test

/** Capturas de la tarjeta de una clave (gradle recordPaparazziDebug). */
class CapturasTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 0.1)

    private fun semana(l: String, d: String, v: Int, c: Int, pagada: Boolean = false, enCurso: Boolean = false) =
        SemanaCobro.newBuilder().setLunes(l).setDomingo(d).setViajes(v).setCotizaciones(c)
            .setPlataforma(v * 0.7 + c * 0.5).setAsociacion(v * 0.5 + c * 0.5).setTotal(v * 1.2 + c * 1.0)
            .setPagada(pagada).setEnCurso(enCurso).apply { if (pagada) { pagadoEn = 1794500000; cobradoPor = "Martha" } }.build()

    @Test
    fun claves() {
        val debe = ClaveCobro.newBuilder().setConductorId("a").setMovil(28).setClave(71).setActivo(true)
            .addPendientes(semana("2026-11-02", "2026-11-08", 31, 4))
            .addPendientes(semana("2026-11-09", "2026-11-15", 27, 2))
            .setDebe(31 * 1.2 + 4 + 27 * 1.2 + 2)
            .setEnCurso(semana("2026-11-16", "2026-11-22", 5, 1, enCurso = true))
            .addPagadas(semana("2026-10-26", "2026-11-01", 29, 3, pagada = true))
            .build()
        val suspendido = ClaveCobro.newBuilder().setConductorId("b").setMovil(28).setClave(72).setActivo(true)
            .setSuspendido(true).setSuspendidoEn(1794700000)
            .addPendientes(semana("2026-11-09", "2026-11-15", 12, 0)).setDebe(14.4)
            .setEnCurso(semana("2026-11-16", "2026-11-22", 0, 0, enCurso = true)).build()
        val alCorriente = ClaveCobro.newBuilder().setConductorId("c").setMovil(28).setClave(73).setActivo(true)
            .setEnCurso(semana("2026-11-16", "2026-11-22", 3, 0, enCurso = true)).build()
        for ((nombre, c) in listOf("debe" to debe, "suspendido" to suspendido, "al_corriente" to alCorriente)) {
            paparazzi.snapshot(nombre) {
                Tema {
                    Column(Modifier.background(C.fondo).padding(18.dp)) {
                        TarjetaClave(c, trabajando = false, ocupado = false, pedir = {}, suspender = {}, pagar = { _, _ -> }, deshacer = {})
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }
        }
    }
}
