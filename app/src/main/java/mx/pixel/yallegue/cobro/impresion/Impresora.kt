package mx.pixel.yallegue.cobro.impresion

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/** Una impresora emparejada en el teléfono. */
data class Emparejada(val nombre: String, val direccion: String)

/**
 * Impresora de tickets por Bluetooth (perfil de puerto serie, como las
 * compatibles con Epson). Se empareja una vez en Ajustes › Bluetooth del
 * teléfono; la app sólo la elige de la lista de emparejadas.
 */
class Impresora(private val context: Context) {
    private val spp: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    /** Android 12 en adelante pide permiso para conectarse a dispositivos cercanos. */
    fun faltaPermiso(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED

    private val adaptador get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun hayBluetooth(): Boolean = adaptador != null

    fun encendido(): Boolean = adaptador?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun emparejadas(): List<Emparejada> {
        if (faltaPermiso()) return emptyList()
        return adaptador?.bondedDevices.orEmpty()
            .map { Emparejada(it.name ?: it.address, it.address) }
            .sortedBy { it.nombre.lowercase() }
    }

    /** Manda el ticket; lanza IOException con un mensaje en español si no se pudo. */
    @SuppressLint("MissingPermission")
    suspend fun imprimir(direccion: String, datos: ByteArray) = withContext(Dispatchers.IO) {
        if (faltaPermiso()) throw IOException("Falta el permiso de Bluetooth para imprimir.")
        val a = adaptador ?: throw IOException("Este teléfono no tiene Bluetooth.")
        if (!a.isEnabled) throw IOException("Enciende el Bluetooth del teléfono para imprimir.")
        val equipo = try { a.getRemoteDevice(direccion) } catch (_: IllegalArgumentException) {
            throw IOException("Elige de nuevo la impresora.")
        }
        var socket: BluetoothSocket? = null
        try {
            socket = try {
                equipo.createRfcommSocketToServiceRecord(spp).also { it.connect() }
            } catch (_: IOException) {
                // Algunas impresoras sólo aceptan la conexión sin cifrar.
                equipo.createInsecureRfcommSocketToServiceRecord(spp).also { it.connect() }
            }
            socket.outputStream.apply {
                write(datos)
                flush()
            }
            // Dar tiempo a que la impresora reciba todo antes de cerrar.
            delay(600)
        } catch (_: IOException) {
            throw IOException("No se pudo conectar con la impresora. Revisa que esté encendida, con papel y cerca del teléfono.")
        } finally {
            try { socket?.close() } catch (_: IOException) {}
        }
    }
}
