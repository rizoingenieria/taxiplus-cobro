package mx.pixel.yallegue.cobro.impresion

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.text.Normalizer
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Ticket de 80 mm para impresoras compatibles con Epson (ESC/POS): 48
 * caracteres por renglón con la letra normal (Font A, 576 puntos).
 *
 * Las letras con acento van en la página de códigos PC850 (ESC t 2), que
 * traen las impresoras compatibles con Epson. Si el teléfono no tiene esa
 * codificación, se imprime sin acentos.
 */
class Ticket(private val ancho: Int = 48) {
    private val out = ByteArrayOutputStream()
    private val codificacion: Charset? = try { Charset.forName("IBM850") } catch (_: Exception) { null }

    init {
        out.write(byteArrayOf(0x1B, 0x40))       // ESC @  reiniciar
        out.write(byteArrayOf(0x1B, 0x74, 0x02)) // ESC t 2  página PC850
    }

    private fun bytes(texto: String): ByteArray {
        val c = codificacion
        if (c != null) return texto.toByteArray(c)
        val sin = Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
        return sin.toByteArray(Charsets.US_ASCII)
    }

    private fun alinear(n: Int) = out.write(byteArrayOf(0x1B, 0x61, n.toByte()))   // ESC a
    private fun negrita(si: Boolean) = out.write(byteArrayOf(0x1B, 0x45, if (si) 1 else 0)) // ESC E
    /** GS ! : 0x00 normal, 0x11 doble alto y ancho, 0x01 doble alto. */
    private fun tamano(n: Int) = out.write(byteArrayOf(0x1D, 0x21, n.toByte()))

    fun renglon(texto: String = ""): Ticket {
        out.write(bytes(texto))
        out.write(0x0A)
        return this
    }

    fun centro(texto: String, grande: Boolean = false, fuerte: Boolean = false): Ticket {
        alinear(1)
        if (fuerte) negrita(true)
        if (grande) tamano(0x11)
        // A doble ancho caben la mitad de letras.
        val max = if (grande) ancho / 2 else ancho
        partir(texto, max).forEach { renglon(it) }
        if (grande) tamano(0x00)
        if (fuerte) negrita(false)
        alinear(0)
        return this
    }

    /** «Etiqueta ........ valor» en un renglón. */
    fun par(izq: String, der: String, fuerte: Boolean = false, alto: Boolean = false): Ticket {
        if (fuerte) negrita(true)
        if (alto) tamano(0x01)
        renglon(columnas(izq, der, ancho))
        if (alto) tamano(0x00)
        if (fuerte) negrita(false)
        return this
    }

    fun linea(c: Char = '-'): Ticket = renglon(c.toString().repeat(ancho))

    fun espacio(n: Int = 1): Ticket {
        repeat(n) { out.write(0x0A) }
        return this
    }

    /** Avanza el papel y corta (si la impresora tiene cortador). */
    fun cortar(): ByteArray {
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x03)) // GS V B 3: avanzar y corte parcial
        return out.toByteArray()
    }

    companion object {
        fun columnas(izq: String, der: String, ancho: Int): String {
            val espacio = ancho - der.length
            val i = if (izq.length > espacio - 1) izq.take(maxOf(0, espacio - 1)) else izq
            return i + " ".repeat(maxOf(1, ancho - i.length - der.length)) + der
        }

        fun partir(texto: String, max: Int): List<String> {
            val out = mutableListOf<String>()
            var actual = ""
            for (p in texto.split(" ")) {
                if (actual.isEmpty()) actual = p
                else if (actual.length + 1 + p.length <= max) actual += " $p"
                else { out += actual; actual = p }
            }
            if (actual.isNotEmpty()) out += actual
            return out.flatMap { it.chunked(max) }
        }
    }
}

private val mx = Locale("es", "MX")
private val zona = ZoneId.of("America/Mexico_City")
private val fechaHora = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", mx)
private val fechaCorta = DateTimeFormatter.ofPattern("dd/MM/yyyy", mx)

fun dinero(x: Double): String {
    val f = NumberFormat.getNumberInstance(Locale.US).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }
    return "$" + f.format(x)
}

fun fechaTicket(d: String): String = try { LocalDate.parse(d).format(fechaCorta) } catch (_: Exception) { d }

/** Lo que imprime el recibo de un pago. */
data class Recibo(
    val marca: String,
    val folio: Int,
    val pagadoEn: Long,
    val quien: String,        // «Móvil-clave 07-40» o el nombre si no tiene
    val desde: String,
    val hasta: String,
    val viajesApp: Int, val importeApp: Double,
    val viajesCalle: Int, val importeCalle: Double,
    val cotizaciones: Int, val importeCot: Double,
    val total: Double,
    val cobradoPor: String,
    val reimpresion: Boolean = false,
)

fun recibo(r: Recibo): ByteArray {
    val t = Ticket()
    t.centro(r.marca.uppercase(), grande = true, fuerte = true)
    t.centro("Recibo de pago de cuotas")
    if (r.reimpresion) t.centro("(reimpresión)")
    t.linea('=')
    t.par("Folio", r.folio.toString().padStart(6, '0'), fuerte = true)
    t.par("Fecha de pago", Instant.ofEpochSecond(r.pagadoEn).atZone(zona).format(fechaHora))
    t.par("Conductor", r.quien, fuerte = true)
    t.par("Periodo", "${fechaTicket(r.desde)} al ${fechaTicket(r.hasta)}")
    t.linea()
    t.renglon(Ticket.columnas("Concepto", "Cant.     Importe", 48))
    t.linea()
    fun concepto(nombre: String, n: Int, importe: Double) =
        t.renglon(Ticket.columnas(nombre, n.toString().padStart(5) + dinero(importe).padStart(12), 48))
    concepto("Viajes por la app", r.viajesApp, r.importeApp)
    concepto("Viajes de la calle", r.viajesCalle, r.importeCalle)
    concepto("Cotizaciones sin viaje", r.cotizaciones, r.importeCot)
    t.linea()
    t.par("TOTAL PAGADO", dinero(r.total), fuerte = true, alto = true)
    t.linea('=')
    if (r.cobradoPor.isNotBlank()) t.renglon("Recibió: ${r.cobradoPor}")
    t.espacio()
    t.centro("Gracias por su pago.")
    t.centro("Conserve este comprobante.")
    t.espacio(2)
    return t.cortar()
}

/** Un renglón de la lista del periodo. */
data class RenglonLista(val quien: String, val app: Int, val calle: Int, val cot: Int, val total: Double, val estado: String)

fun listaPeriodo(marca: String, desde: String, hasta: String, renglones: List<RenglonLista>, total: Double, cobrado: Double, impreso: Long): ByteArray {
    val t = Ticket()
    t.centro(marca.uppercase(), grande = true, fuerte = true)
    t.centro("Lista de cobro")
    t.centro("${fechaTicket(desde)} al ${fechaTicket(hasta)}")
    t.linea('=')
    // Móvil-clave(9) App(4) Calle(6) Cot(5) Total(11) Estado(13) = 48
    t.renglon("Móvil".padEnd(9) + "App".padStart(4) + "Calle".padStart(6) + "Cot".padStart(5) + "Total".padStart(11) + "Estado".padStart(13))
    t.linea()
    for (r in renglones) {
        // Sin móvil-clave va el nombre, en su propio renglón.
        val q = if (r.quien.length > 9) {
            t.renglon(r.quien.take(48))
            "".padEnd(9)
        } else r.quien.padEnd(9)
        t.renglon(q + r.app.toString().padStart(4) + r.calle.toString().padStart(6) + r.cot.toString().padStart(5) +
            dinero(r.total).padStart(11) + r.estado.take(12).padStart(13))
    }
    t.linea()
    t.par("Total del periodo", dinero(total), fuerte = true)
    t.par("Cobrado", dinero(cobrado))
    t.par("Por cobrar", dinero(total - cobrado), fuerte = true)
    t.linea('=')
    t.renglon("Impresa el " + Instant.ofEpochSecond(impreso).atZone(zona).format(fechaHora))
    t.espacio(2)
    return t.cortar()
}
