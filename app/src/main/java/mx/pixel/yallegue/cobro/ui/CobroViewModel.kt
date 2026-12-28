package mx.pixel.yallegue.cobro.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import mx.pixel.yallegue.cobro.BuildConfig
import mx.pixel.yallegue.cobro.data.Ajustes
import mx.pixel.yallegue.cobro.data.Cobro
import mx.pixel.yallegue.cobro.data.Sesion
import mx.pixel.yallegue.cobro.data.SesionTerminada
import mx.pixel.yallegue.cobro.data.mensaje
import mx.pixel.yallegue.cobro.impresion.Emparejada
import mx.pixel.yallegue.cobro.impresion.Impresora
import mx.pixel.yallegue.cobro.impresion.Recibo
import mx.pixel.yallegue.cobro.impresion.RenglonLista
import mx.pixel.yallegue.cobro.impresion.listaPeriodo
import mx.pixel.yallegue.cobro.impresion.recibo
import mx.pixel.yallegue.proto.v1.FilaCobro
import mx.pixel.yallegue.proto.v1.ListaCobroResponse
import mx.pixel.yallegue.proto.v1.OperatorChallengeKind
import mx.pixel.yallegue.proto.v1.PagoCobro
import java.time.LocalDate
import java.time.ZoneId

sealed interface Pantalla {
    data object Cargando : Pantalla
    data object Entrar : Pantalla
    /** Primera vez: dar de alta el código de 6 dígitos en la app de autenticación. */
    data class Alta(val reto: String, val uri: String, val secreto: String) : Pantalla
    data class Codigo(val reto: String) : Pantalla
    /** Elegir de qué fecha a qué fecha se cobra. */
    data object Periodo : Pantalla
    /** Todos los que generaron cuota en el periodo. */
    data object Lista : Pantalla
    /** Una fila de la lista: cobrar, imprimir, deshacer, suspender. */
    data class Detalle(val conductorId: String) : Pantalla
}

enum class Filtro(val texto: String) { Todos("Todos"), Deben("Deben"), Pagaron("Pagaron") }

/** Qué se quiere imprimir cuando todavía no hay impresora elegida. */
sealed interface Impreso {
    data class DeRecibo(val fila: FilaCobro, val pago: PagoCobro, val reimpresion: Boolean) : Impreso
    data object DeLista : Impreso
}

val zonaMX: ZoneId = ZoneId.of("America/Mexico_City")

fun hoyMX(): LocalDate = LocalDate.now(zonaMX)

/** El último viernes ya terminado (ayer si hoy es sábado). */
fun ultimoViernes(hoy: LocalDate = hoyMX()): LocalDate {
    // DayOfWeek: lunes=1 … viernes=5 … domingo=7. Días desde el viernes anterior (1..7).
    val atras = ((hoy.dayOfWeek.value - 5 + 7) % 7).let { if (it == 0) 7 else it }
    return hoy.minusDays(atras.toLong())
}

/** Quien aparece en pantalla y en el recibo: móvil-clave, o el nombre si no tiene. */
fun quien(f: FilaCobro): String =
    if (f.movil > 0 && f.clave > 0) "${f.movil}-${f.clave}" else f.nombre.ifBlank { "Sin móvil-clave" }

class CobroViewModel(app: Application) : AndroidViewModel(app) {
    private val cobro = Cobro(Sesion(app))
    private val ajustes = Ajustes(app)
    val impresora = Impresora(app)

    var pantalla by mutableStateOf<Pantalla>(Pantalla.Cargando); private set
    var ocupado by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var aviso by mutableStateOf<String?>(null)
    val usuario get() = cobro.usuario

    // Periodo (de sábado a viernes por omisión)
    var desde by mutableStateOf(ultimoViernes().minusDays(6)); private set
    var hasta by mutableStateOf(ultimoViernes()); private set

    // Lista
    var lista by mutableStateOf<ListaCobroResponse?>(null); private set
    var filtro by mutableStateOf(Filtro.Todos)
    /** id del conductor con una operación en curso. */
    var trabajando by mutableStateOf<String?>(null); private set

    // Impresión
    var elegida by mutableStateOf<Emparejada?>(null); private set
    var imprimiendo by mutableStateOf(false); private set
    /** Lo que se imprimirá en cuanto se elija una impresora. */
    var porImprimir by mutableStateOf<Impreso?>(null)
    /** Se abrió «Impresora» para elegir o cambiar, sin nada por imprimir. */
    var eligiendoImpresora by mutableStateOf(false)

    init {
        viewModelScope.launch {
            elegida = ajustes.impresora()
            pantalla = if (cobro.retomar()) Pantalla.Periodo else Pantalla.Entrar
        }
    }

    private fun sesionTerminada(e: SesionTerminada) {
        lista = null
        error = mensaje(e)
        pantalla = Pantalla.Entrar
    }

    private fun tarea(bloque: suspend () -> Unit) {
        if (ocupado) return
        ocupado = true
        error = null
        viewModelScope.launch {
            try {
                bloque()
            } catch (e: SesionTerminada) {
                sesionTerminada(e)
            } catch (e: Exception) {
                error = mensaje(e)
            } finally {
                ocupado = false
            }
        }
    }

    // ---------- Acceso ----------

    fun entrar(usuario: String, password: String) = tarea {
        val r = cobro.entrar(usuario, password)
        pantalla = when (r.kind) {
            OperatorChallengeKind.OPERATOR_CHALLENGE_KIND_ENROLL_TOTP -> {
                val e = cobro.enrolar(r.challengeId)
                Pantalla.Alta(r.challengeId, e.otpauthUri, e.secretBase32)
            }
            else -> Pantalla.Codigo(r.challengeId)
        }
    }

    fun codigo(codigo: String) = tarea {
        when (val p = pantalla) {
            is Pantalla.Alta -> cobro.confirmar(p.reto, codigo)
            is Pantalla.Codigo -> cobro.verificar(p.reto, codigo)
            else -> return@tarea
        }
        pantalla = Pantalla.Periodo
    }

    fun volverAEntrar() {
        error = null
        pantalla = Pantalla.Entrar
    }

    /** Los que se suspenderían al salir: no pagaron todo y todavía reciben viajes. */
    fun sinPagarActivos(): List<FilaCobro> =
        lista?.filasList.orEmpty().filter { it.estado != "pagado" && !it.suspendido }

    /** Sale; si se pidió, antes suspende a los que no pagaron el periodo de la lista. */
    fun salir(suspenderPendientes: Boolean) = tarea {
        val l = lista
        if (suspenderPendientes && l != null) {
            val n = cobro.suspenderPendientes(l.desde, l.hasta)
            aviso = if (n == 1) "Se suspendió a 1 conductor" else "Se suspendió a $n conductores"
        }
        cobro.salir()
        lista = null
        filtro = Filtro.Todos
        pantalla = Pantalla.Entrar
    }

    // ---------- Periodo y lista ----------

    fun elegirPeriodo(d: LocalDate, h: LocalDate) {
        val hoy = hoyMX()
        val a = minOf(d, h)
        val b = minOf(maxOf(d, h), hoy)
        desde = minOf(a, b)
        hasta = b
    }

    fun verLista() = tarea {
        lista = cobro.lista(desde.toString(), hasta.toString())
        filtro = Filtro.Todos
        pantalla = Pantalla.Lista
    }

    fun recargar() = tarea { lista = cobro.lista(desde.toString(), hasta.toString()) }

    fun cambiarPeriodo() {
        error = null
        pantalla = Pantalla.Periodo
    }

    fun filasVisibles(): List<FilaCobro> = lista?.filasList.orEmpty().filter {
        when (filtro) {
            Filtro.Todos -> true
            Filtro.Deben -> it.estado != "pagado"
            Filtro.Pagaron -> it.estado == "pagado"
        }
    }

    fun abrir(f: FilaCobro) {
        error = null
        pantalla = Pantalla.Detalle(f.conductorId)
    }

    fun volverALista() {
        error = null
        pantalla = Pantalla.Lista
    }

    fun fila(id: String): FilaCobro? = lista?.filasList?.firstOrNull { it.conductorId == id }

    /** Cambia una fila y rehace los totales de la lista. */
    private fun reemplazar(nueva: FilaCobro) {
        val l = lista ?: return
        val filas = l.filasList.map { if (it.conductorId == nueva.conductorId) nueva else it }
        lista = l.toBuilder()
            .clearFilas().addAllFilas(filas)
            .setCobrado(filas.sumOf { it.pagado })
            .setPendiente(filas.sumOf { it.pendiente })
            .setPagaron(filas.count { it.estado == "pagado" })
            .setDeben(filas.count { it.estado != "pagado" })
            .build()
    }

    private fun sobreFila(f: FilaCobro, accion: suspend () -> Unit) {
        if (trabajando != null) return
        trabajando = f.conductorId
        error = null
        viewModelScope.launch {
            try {
                accion()
            } catch (e: SesionTerminada) {
                sesionTerminada(e)
            } catch (e: Exception) {
                error = mensaje(e)
            } finally {
                trabajando = null
            }
        }
    }

    /** Cobra; si imprimir, manda el recibo en cuanto queda registrado. */
    fun cobrar(f: FilaCobro, imprimir: Boolean) = sobreFila(f) {
        val l = lista ?: return@sobreFila
        val nueva = cobro.cobrar(f.conductorId, l.desde, l.hasta)
        reemplazar(nueva)
        aviso = "Cobrado a ${quien(nueva)}: ${pesos(nueva.pagosList.firstOrNull()?.total ?: f.pendiente)}"
        val pago = nueva.pagosList.firstOrNull()
        if (imprimir && pago != null) imprimirRecibo(nueva, pago, reimpresion = false)
    }

    fun deshacer(f: FilaCobro, p: PagoCobro) = sobreFila(f) {
        val l = lista ?: return@sobreFila
        reemplazar(cobro.deshacer(p.folio, l.desde, l.hasta))
        aviso = "Se deshizo el pago ${p.folio} de ${quien(f)}"
    }

    fun suspender(f: FilaCobro, si: Boolean) = sobreFila(f) {
        val c = cobro.suspender(f.conductorId, si)
        reemplazar(f.toBuilder().setSuspendido(c.suspendido).build())
        aviso = if (c.suspendido) "${quien(f)} suspendido: no recibirá viajes" else "${quien(f)} activo: ya recibe viajes"
    }

    // ---------- Impresión ----------

    fun guardarImpresora(e: Emparejada) {
        elegida = e
        eligiendoImpresora = false
        viewModelScope.launch { ajustes.guardarImpresora(e) }
        when (val p = porImprimir) {
            is Impreso.DeRecibo -> imprimirRecibo(p.fila, p.pago, p.reimpresion)
            Impreso.DeLista -> imprimirLista()
            null -> {}
        }
        porImprimir = null
    }

    fun imprimirRecibo(f: FilaCobro, p: PagoCobro, reimpresion: Boolean) {
        val datos = recibo(
            Recibo(
                marca = BuildConfig.BRAND_NAME, folio = p.folio, pagadoEn = p.pagadoEn, quien = quien(f),
                desde = p.desde, hasta = p.hasta,
                viajesApp = p.viajesApp, importeApp = p.importeApp,
                viajesCalle = p.viajesCalle, importeCalle = p.importeCalle,
                cotizaciones = p.cotizaciones, importeCot = p.importeCotizaciones,
                total = p.total, cobradoPor = p.cobradoPor, reimpresion = reimpresion,
            ),
        )
        mandar(datos) { porImprimir = Impreso.DeRecibo(f, p, reimpresion) }
    }

    fun imprimirLista() {
        val l = lista ?: return
        val renglones = l.filasList.map {
            RenglonLista(
                quien(it), it.viajesApp, it.viajesCalle, it.cotizaciones, it.total,
                when (it.estado) { "pagado" -> "Pagado"; "parcial" -> "Debe " + pesosCorto(it.pendiente); else -> "Pendiente" },
            )
        }
        val datos = listaPeriodo(BuildConfig.BRAND_NAME, l.desde, l.hasta, renglones, l.total, l.cobrado, System.currentTimeMillis() / 1000)
        mandar(datos) { porImprimir = Impreso.DeLista }
    }

    private fun mandar(datos: ByteArray, sinImpresora: () -> Unit) {
        val e = elegida
        if (e == null || impresora.faltaPermiso() || !impresora.encendido()) {
            sinImpresora()
            return
        }
        if (imprimiendo) return
        imprimiendo = true
        viewModelScope.launch {
            try {
                impresora.imprimir(e.direccion, datos)
            } catch (x: Exception) {
                error = x.message ?: "No se pudo imprimir."
            } finally {
                imprimiendo = false
            }
        }
    }

}

private fun pesosCorto(x: Double) = pesos(x).replace(".00", "")
