package mx.pixel.yallegue.cobro.impresion

import mx.pixel.yallegue.cobro.ui.sabadoDe
import mx.pixel.yallegue.cobro.ui.ultimoViernes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TicketTest {
    @Test
    fun columnasLlenan48() {
        assertEquals(48, Ticket.columnas("Folio", "000128", 48).length)
        assertEquals(48, Ticket.columnas("Un texto muy largo que no cabe en el renglón del ticket", "$1,234.00", 48).length)
    }

    @Test
    fun reciboTraeLoEsencial() {
        val b = recibo(
            Recibo(
                "TAXI PLUS Coatepec", 128, 1798300000, "7-40", "2026-12-19", "2026-12-25",
                11, 77.0, 2, 14.0, 5, 15.0, 106.0, "martha",
            ),
        )
        val texto = String(b, charset("IBM850"))
        listOf("TAXI PLUS COATEPEC", "Recibo de pago", "000128", "7-40", "19/12/2026 al 25/12/2026", "TOTAL PAGADO", "$106.00", "Recibió: martha")
            .forEach { assertTrue("falta «$it»", texto.contains(it)) }
        // Sin firma.
        assertTrue(!texto.contains("Firma", ignoreCase = true))
        // Empieza reiniciando la impresora y termina con el corte.
        assertEquals(0x1B.toByte(), b[0]); assertEquals(0x40.toByte(), b[1])
        assertEquals(0x1D.toByte(), b[b.size - 4]); assertEquals(0x56.toByte(), b[b.size - 3])
    }

    @Test
    fun semanaDeSabadoAViernes() {
        // sábado 26 dic 2026 → la semana pasada terminó ayer
        assertEquals(LocalDate.of(2026, 12, 25), ultimoViernes(LocalDate.of(2026, 12, 26)))
        // viernes 25 → la anterior (el viernes en curso aún no termina)
        assertEquals(LocalDate.of(2026, 12, 18), ultimoViernes(LocalDate.of(2026, 12, 25)))
        // lunes 28
        assertEquals(LocalDate.of(2026, 12, 25), ultimoViernes(LocalDate.of(2026, 12, 28)))
        assertEquals(LocalDate.of(2026, 12, 19), sabadoDe(LocalDate.of(2026, 12, 25)))
        assertEquals(LocalDate.of(2026, 12, 26), sabadoDe(LocalDate.of(2026, 12, 26)))
    }
}
