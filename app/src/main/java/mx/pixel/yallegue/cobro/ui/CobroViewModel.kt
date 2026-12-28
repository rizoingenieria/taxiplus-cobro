package mx.pixel.yallegue.cobro.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import mx.pixel.yallegue.cobro.data.Cobro
import mx.pixel.yallegue.cobro.data.Sesion
import mx.pixel.yallegue.cobro.data.SesionTerminada
import mx.pixel.yallegue.cobro.data.mensaje
import mx.pixel.yallegue.proto.v1.ClaveCobro
import mx.pixel.yallegue.proto.v1.MovilCobro
import mx.pixel.yallegue.proto.v1.OperatorChallengeKind

sealed interface Pantalla {
    data object Cargando : Pantalla
    data object Entrar : Pantalla
    /** Primera vez: dar de alta el código de 6 dígitos en la app de autenticación. */
    data class Alta(val reto: String, val uri: String, val secreto: String) : Pantalla
    data class Codigo(val reto: String) : Pantalla
    data object Cobrar : Pantalla
}

class CobroViewModel(app: Application) : AndroidViewModel(app) {
    private val cobro = Cobro(Sesion(app))

    var pantalla by mutableStateOf<Pantalla>(Pantalla.Cargando); private set
    var ocupado by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var aviso by mutableStateOf<String?>(null)
    val usuario get() = cobro.usuario

    // Cobrar
    var movilTexto by mutableStateOf("")
    var movil by mutableStateOf<MovilCobro?>(null); private set
    /** id del conductor con una operación en curso. */
    var trabajando by mutableStateOf<String?>(null); private set

    init {
        viewModelScope.launch { pantalla = if (cobro.retomar()) Pantalla.Cobrar else Pantalla.Entrar }
    }

    private fun tarea(bloque: suspend () -> Unit) {
        if (ocupado) return
        ocupado = true
        error = null
        viewModelScope.launch {
            try {
                bloque()
            } catch (e: SesionTerminada) {
                movil = null
                error = mensaje(e)
                pantalla = Pantalla.Entrar
            } catch (e: Exception) {
                error = mensaje(e)
            } finally {
                ocupado = false
            }
        }
    }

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
        pantalla = Pantalla.Cobrar
    }

    fun volverAEntrar() {
        error = null
        pantalla = Pantalla.Entrar
    }

    fun salir() = viewModelScope.launch {
        cobro.salir()
        movil = null
        movilTexto = ""
        pantalla = Pantalla.Entrar
    }

    fun buscar() {
        val n = movilTexto.toIntOrNull()
        if (n == null || n <= 0) {
            error = "Escribe el número de móvil."
            return
        }
        tarea { movil = cobro.buscar(n) }
    }

    fun limpiar() {
        movil = null
        movilTexto = ""
        error = null
    }

    private fun sobreClave(c: ClaveCobro, texto: String, accion: suspend () -> ClaveCobro) {
        if (trabajando != null) return
        trabajando = c.conductorId
        error = null
        viewModelScope.launch {
            try {
                val nueva = accion()
                movil = movil?.let { m ->
                    m.toBuilder().apply {
                        val i = clavesList.indexOfFirst { it.conductorId == nueva.conductorId }
                        if (i >= 0) setClaves(i, nueva)
                    }.build()
                }
                aviso = texto
            } catch (e: SesionTerminada) {
                movil = null
                error = mensaje(e)
                pantalla = Pantalla.Entrar
            } catch (e: Exception) {
                error = mensaje(e)
            } finally {
                trabajando = null
            }
        }
    }

    fun suspender(c: ClaveCobro, si: Boolean) =
        sobreClave(c, if (si) "${clave(c)} suspendido: no recibirá viajes" else "${clave(c)} activo: ya recibe viajes") {
            cobro.suspender(c.conductorId, si)
        }

    /** semanas vacía = todas las pendientes. */
    fun pagar(c: ClaveCobro, semanas: List<String>, total: Double) =
        sobreClave(c, "Cobrado a ${clave(c)}: ${pesos(total)}") { cobro.pagar(c.conductorId, semanas) }

    fun deshacer(c: ClaveCobro, semana: String) =
        sobreClave(c, "Se deshizo el pago de ${clave(c)}") { cobro.deshacer(c.conductorId, semana) }
}
