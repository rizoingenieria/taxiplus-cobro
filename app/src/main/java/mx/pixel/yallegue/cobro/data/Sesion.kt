package mx.pixel.yallegue.cobro.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.almacen by preferencesDataStore(name = "sesion")

/** La sesión de la cobradora en el teléfono: sólo los tokens y su nombre. */
class Sesion(private val context: Context) {
    private object K {
        val ACCESO = stringPreferencesKey("acceso")
        val RENOVAR = stringPreferencesKey("renovar")
        val USUARIO = stringPreferencesKey("usuario")
    }

    data class Guardada(val acceso: String, val renovar: String, val usuario: String)

    suspend fun leer(): Guardada? {
        val p = context.almacen.data.first()
        val a = p[K.ACCESO] ?: return null
        val r = p[K.RENOVAR] ?: return null
        return Guardada(a, r, p[K.USUARIO].orEmpty())
    }

    suspend fun guardar(g: Guardada) {
        context.almacen.edit {
            it[K.ACCESO] = g.acceso
            it[K.RENOVAR] = g.renovar
            it[K.USUARIO] = g.usuario
        }
    }

    suspend fun borrar() {
        context.almacen.edit { it.clear() }
    }
}
