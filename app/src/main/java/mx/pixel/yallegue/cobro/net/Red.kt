package mx.pixel.yallegue.cobro.net

import io.grpc.CallOptions
import io.grpc.Channel
import io.grpc.ClientCall
import io.grpc.ClientInterceptor
import io.grpc.ForwardingClientCall
import io.grpc.ManagedChannel
import io.grpc.ManagedChannelBuilder
import io.grpc.Metadata
import io.grpc.MethodDescriptor
import java.util.concurrent.TimeUnit

/** El mismo servidor que la app del conductor y la consola. */
object Servidor {
    const val HOST = "api.taxiplus.com.mx"
    const val PUERTO = 443
}

/** Token de acceso vigente (en memoria; en disco lo guarda Sesion). */
class Tokens {
    @Volatile var acceso: String? = null
}

/** Canal gRPC con TLS, el token en cada llamada y tiempo límite. */
class Red(tokens: Tokens) {
    val canal: ManagedChannel = ManagedChannelBuilder
        .forAddress(Servidor.HOST, Servidor.PUERTO)
        .useTransportSecurity()
        .intercept(ConToken(tokens), TiempoLimite)
        .build()
}

private class ConToken(private val tokens: Tokens) : ClientInterceptor {
    override fun <Q, R> interceptCall(method: MethodDescriptor<Q, R>, opciones: CallOptions, next: Channel): ClientCall<Q, R> =
        object : ForwardingClientCall.SimpleForwardingClientCall<Q, R>(next.newCall(method, opciones)) {
            override fun start(oyente: Listener<R>, headers: Metadata) {
                tokens.acceso?.let { headers.put(AUTORIZACION, "Bearer $it") }
                super.start(oyente, headers)
            }
        }

    private companion object {
        val AUTORIZACION: Metadata.Key<String> = Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)
    }
}

/** Con mala señal una llamada puede no volver nunca: a los 20 s se da por perdida. */
private object TiempoLimite : ClientInterceptor {
    override fun <Q, R> interceptCall(method: MethodDescriptor<Q, R>, opciones: CallOptions, next: Channel): ClientCall<Q, R> =
        next.newCall(method, if (opciones.deadline == null) opciones.withDeadlineAfter(20, TimeUnit.SECONDS) else opciones)
}
