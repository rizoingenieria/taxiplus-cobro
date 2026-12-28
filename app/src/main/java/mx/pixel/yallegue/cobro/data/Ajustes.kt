package mx.pixel.yallegue.cobro.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import mx.pixel.yallegue.cobro.impresion.Emparejada

private val Context.ajustes by preferencesDataStore(name = "ajustes")

/** La impresora elegida (se queda aunque se salga de la sesión). */
class Ajustes(private val context: Context) {
    private object K {
        val NOMBRE = stringPreferencesKey("impresora_nombre")
        val DIRECCION = stringPreferencesKey("impresora_direccion")
    }

    suspend fun impresora(): Emparejada? {
        val p = context.ajustes.data.first()
        val d = p[K.DIRECCION] ?: return null
        return Emparejada(p[K.NOMBRE] ?: d, d)
    }

    suspend fun guardarImpresora(e: Emparejada) {
        context.ajustes.edit {
            it[K.NOMBRE] = e.nombre
            it[K.DIRECCION] = e.direccion
        }
    }
}
