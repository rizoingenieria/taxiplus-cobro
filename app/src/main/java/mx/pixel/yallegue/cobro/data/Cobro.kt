package mx.pixel.yallegue.cobro.data

import io.grpc.Status
import io.grpc.StatusException
import mx.pixel.yallegue.cobro.net.Red
import mx.pixel.yallegue.cobro.net.Tokens
import mx.pixel.yallegue.proto.v1.AuthServiceGrpcKt.AuthServiceCoroutineStub
import mx.pixel.yallegue.proto.v1.ClaveCobro
import mx.pixel.yallegue.proto.v1.CobranzaServiceGrpcKt.CobranzaServiceCoroutineStub
import mx.pixel.yallegue.proto.v1.EnrollOperatorTotpResponse
import mx.pixel.yallegue.proto.v1.LoginOperatorResponse
import mx.pixel.yallegue.proto.v1.MovilCobro
import mx.pixel.yallegue.proto.v1.VerifyOtpResponse
import mx.pixel.yallegue.proto.v1.buscarMovilRequest
import mx.pixel.yallegue.proto.v1.confirmOperatorTotpRequest
import mx.pixel.yallegue.proto.v1.deshacerPagoRequest
import mx.pixel.yallegue.proto.v1.enrollOperatorTotpRequest
import mx.pixel.yallegue.proto.v1.loginOperatorRequest
import mx.pixel.yallegue.proto.v1.marcarSemanasRequest
import mx.pixel.yallegue.proto.v1.refreshTokenRequest
import mx.pixel.yallegue.proto.v1.suspenderRequest
import mx.pixel.yallegue.proto.v1.verifyOperatorTotpRequest

/** La sesión venció o la cuenta ya no es de cobranza: hay que volver a entrar. */
class SesionTerminada(msg: String) : Exception(msg)

/** Acceso (usuario, contraseña y código de 6 dígitos) y llamadas de cobro. */
class Cobro(private val sesion: Sesion) {
    private val tokens = Tokens()
    private val red = Red(tokens)
    private val auth = AuthServiceCoroutineStub(red.canal)
    private val cobranza = CobranzaServiceCoroutineStub(red.canal)
    private var renovar: String? = null
    var usuario: String = ""
        private set

    /** Retoma la sesión guardada; false si hay que entrar. */
    suspend fun retomar(): Boolean {
        val g = sesion.leer() ?: return false
        tokens.acceso = g.acceso
        renovar = g.renovar
        usuario = g.usuario
        return true
    }

    suspend fun entrar(user: String, password: String): LoginOperatorResponse {
        usuario = user.trim()
        return auth.loginOperator(loginOperatorRequest { username = user.trim(); this.password = password })
    }

    suspend fun enrolar(reto: String): EnrollOperatorTotpResponse =
        auth.enrollOperatorTotp(enrollOperatorTotpRequest { challengeId = reto })

    suspend fun confirmar(reto: String, codigo: String) =
        guardar(auth.confirmOperatorTotp(confirmOperatorTotpRequest { challengeId = reto; code = codigo }))

    suspend fun verificar(reto: String, codigo: String) =
        guardar(auth.verifyOperatorTotp(verifyOperatorTotpRequest { challengeId = reto; code = codigo }))

    private suspend fun guardar(t: VerifyOtpResponse) {
        if (!esCobranza(t.accessToken)) {
            throw SesionTerminada("Ese usuario no es de cobranza. Pide en la central un usuario con rol «Cobranza».")
        }
        tokens.acceso = t.accessToken
        renovar = t.refreshToken
        sesion.guardar(Sesion.Guardada(t.accessToken, t.refreshToken, usuario))
    }

    suspend fun salir() {
        tokens.acceso = null
        renovar = null
        sesion.borrar()
    }

    suspend fun buscar(movil: Int): MovilCobro = conSesion { cobranza.buscarMovil(buscarMovilRequest { this.movil = movil }) }

    suspend fun suspender(id: String, si: Boolean): ClaveCobro =
        conSesion { cobranza.suspender(suspenderRequest { conductorId = id; suspendido = si }) }

    /** semanas vacía = todas las pendientes. */
    suspend fun pagar(id: String, semanas: List<String>): ClaveCobro =
        conSesion { cobranza.marcarPagado(marcarSemanasRequest { conductorId = id; this.semanas.addAll(semanas) }) }

    suspend fun deshacer(id: String, semana: String): ClaveCobro =
        conSesion { cobranza.deshacerPago(deshacerPagoRequest { conductorId = id; this.semana = semana }) }

    /** Si el token venció, se renueva una vez y se repite la llamada. */
    private suspend fun <T> conSesion(llamada: suspend () -> T): T {
        try {
            return llamada()
        } catch (e: StatusException) {
            if (e.status.code != Status.Code.UNAUTHENTICATED) throw e
        }
        val r = renovar ?: throw SesionTerminada("Entra de nuevo.")
        val t = try {
            auth.refreshToken(refreshTokenRequest { refreshToken = r })
        } catch (e: StatusException) {
            if (e.status.code == Status.Code.UNAVAILABLE || e.status.code == Status.Code.DEADLINE_EXCEEDED) throw e
            salir()
            throw SesionTerminada("Tu sesión terminó. Entra de nuevo.")
        }
        guardar(t)
        return llamada()
    }

    /** El rol va en el token (JWT): la consola de despacho no sirve aquí. */
    private fun esCobranza(jwt: String): Boolean = try {
        val p = jwt.split(".")[1]
        val json = String(android.util.Base64.decode(p, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP))
        Regex("\"role\"\\s*:\\s*\"cobranza\"").containsMatchIn(json)
    } catch (_: Exception) {
        false
    }
}

/** Mensaje para la pantalla: el del servidor (ya viene en español) o uno de red. */
fun mensaje(e: Throwable): String = when (e) {
    is SesionTerminada -> e.message.orEmpty()
    is StatusException -> when (e.status.code) {
        Status.Code.UNAVAILABLE -> "Sin conexión con el servidor. Revisa los datos o el Wi-Fi y vuelve a intentar."
        Status.Code.DEADLINE_EXCEEDED -> "El servidor tardó en responder. Vuelve a intentar."
        Status.Code.UNAUTHENTICATED -> "Usuario, contraseña o código incorrectos."
        else -> e.status.description?.replaceFirstChar { it.uppercase() } ?: "No se pudo completar (${e.status.code})."
    }
    else -> e.message ?: "Algo salió mal."
}
