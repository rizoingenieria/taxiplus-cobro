package mx.pixel.yallegue.cobro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import mx.pixel.yallegue.proto.v1.FilaCobro
import mx.pixel.yallegue.proto.v1.PagoCobro
import org.junit.Rule
import org.junit.Test

/** Capturas de los renglones de la lista (gradle recordPaparazziDebug). */
class CapturasTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 0.1)

    private fun fila(id: String, movil: Int, clave: Int, app: Int, calle: Int, cot: Int, pagado: Double, nombre: String = "", suspendido: Boolean = false): FilaCobro {
        val total = app * 7.0 + calle * 7.0 + cot * 3.0
        val estado = when { pagado >= total -> "pagado"; pagado > 0 -> "parcial"; else -> "pendiente" }
        return FilaCobro.newBuilder().setConductorId(id).setMovil(movil).setClave(clave).setNombre(nombre)
            .setViajesApp(app).setViajesCalle(calle).setCotizaciones(cot)
            .setImporteApp(app * 7.0).setImporteCalle(calle * 7.0).setImporteCotizaciones(cot * 3.0)
            .setTotal(total).setPagado(pagado).setPendiente(total - pagado).setEstado(estado).setSuspendido(suspendido)
            .apply {
                if (pagado > 0) addPagos(
                    PagoCobro.newBuilder().setFolio(128).setDesde("2026-12-19").setHasta("2026-12-25")
                        .setTotal(pagado).setPagadoEn(1798300000).setCobradoPor("martha").build(),
                )
            }.build()
    }

    @Test
    fun lista() {
        val filas = listOf(
            fila("a", 3, 12, 18, 4, 2, 160.0),
            fila("b", 7, 40, 11, 0, 5, 0.0),
            fila("c", 7, 41, 6, 2, 0, 20.0),
            fila("d", 0, 0, 2, 0, 1, 0.0, nombre = "Juan Pérez Hernández", suspendido = true),
        )
        paparazzi.snapshot {
            Tema {
                Column(Modifier.background(C.fondo).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filas.forEach { Renglon(it, trabajando = false) {} }
                }
            }
        }
    }
}
