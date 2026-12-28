package mx.pixel.yallegue.cobro.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.pixel.yallegue.cobro.R
import mx.pixel.yallegue.proto.v1.FilaCobro
import mx.pixel.yallegue.proto.v1.PagoCobro
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Una confirmación pendiente antes de cobrar, suspender o deshacer. */
internal data class Confirmar(val titulo: String, val texto: String, val boton: String, val peligro: Boolean, val accion: () -> Unit)

/** Colores de cada estado: verde pagó, rojo no ha pagado, ámbar pagó una parte. */
internal data class Tono(val color: Color, val fondo: Color, val texto: String)

internal fun tono(f: FilaCobro): Tono = when (f.estado) {
    "pagado" -> Tono(C.bien, C.bienFondo, "Pagó")
    "parcial" -> Tono(C.ambar, C.ambarFondo, "Debe ${pesos(f.pendiente)}")
    else -> Tono(C.mal, C.malFondo, "No ha pagado")
}

/** El sábado que abre la semana de cobro en la que cae d. */
internal fun sabadoDe(d: LocalDate): LocalDate = d.minusDays(((d.dayOfWeek.value - 6 + 7) % 7).toLong())

// ---------- Encabezado y salida ----------

@Composable
private fun Encabezado(vm: CobroViewModel) {
    var salir by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
        Image(painterResource(R.drawable.marca_logo), contentDescription = null, modifier = Modifier.size(40.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Cobro a conductores", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
            if (vm.usuario.isNotBlank()) Text(vm.usuario, fontSize = 15.sp, color = C.suave)
        }
        TextButton(onClick = { salir = true }) { Text("Salir", fontSize = 17.sp, color = C.suave) }
    }
    if (salir) Salir(vm) { salir = false }
}

@Composable
private fun Salir(vm: CobroViewModel, cerrar: () -> Unit) {
    val pendientes = vm.sinPagarActivos()
    val l = vm.lista
    var suspender by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("¿Salir?", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (l != null && pendientes.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().background(C.malFondo, Control)
                            .clickable(role = Role.Checkbox) { suspender = !suspender }.padding(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Checkbox(
                            checked = suspender, onCheckedChange = { suspender = it },
                            colors = CheckboxDefaults.colors(checkedColor = C.mal),
                        )
                        Column(Modifier.padding(top = 10.dp)) {
                            Text(
                                if (pendientes.size == 1) "Suspender al que no pagó" else "Suspender a los ${pendientes.size} que no pagaron",
                                fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.tinta,
                            )
                            Text(
                                "Del ${periodoTexto(l.desde, l.hasta)}. No recibirán viajes hasta que los actives.",
                                fontSize = 16.sp, color = C.suave,
                            )
                        }
                    }
                }
                Text("Para volver a entrar necesitas tu usuario, tu contraseña y el código de 6 dígitos.", fontSize = 17.sp)
                Error(vm.error)
            }
        },
        confirmButton = {
            Button(
                onClick = { cerrar(); vm.salir(suspender) },
                enabled = !vm.ocupado,
                shape = Control,
                colors = ButtonDefaults.buttonColors(containerColor = if (suspender) C.mal else C.tinta),
            ) { Text(if (suspender) "Suspender y salir" else "Salir", fontSize = 18.sp) }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Seguir aquí", fontSize = 18.sp, color = C.suave) } },
    )
}

// ---------- Periodo ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Periodo(vm: CobroViewModel) {
    var otras by remember { mutableStateOf(false) }
    val hoy = hoyMX()
    val inicio = sabadoDe(vm.desde)
    val esSemana = vm.desde == inicio && (vm.hasta == inicio.plusDays(6) || (vm.hasta == hoy && hoy < inicio.plusDays(6)))
    Column(Modifier.fillMaxSize()) {
        Encabezado(vm)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("¿Qué periodo vas a cobrar?", style = MaterialTheme3.titulo)
            Text("La semana de cobro va de sábado a viernes.", fontSize = 18.sp, color = C.suave)
            Hoja {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Flecha("‹", "Semana anterior", activo = true) {
                        val a = inicio.minusDays(7)
                        vm.elegirPeriodo(a, a.plusDays(6))
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            periodoTexto(vm.desde.toString(), vm.hasta.toString()),
                            fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta, textAlign = TextAlign.Center,
                        )
                        val nota = when {
                            !esSemana -> "Fechas elegidas"
                            vm.hasta == ultimoViernes() -> "Semana pasada"
                            vm.hasta >= hoy -> "Semana en curso, hasta hoy"
                            else -> "Semana anterior"
                        }
                        Text(nota, fontSize = 16.sp, color = C.suave)
                    }
                    Flecha("›", "Semana siguiente", activo = inicio.plusDays(7) <= hoy) {
                        val a = inicio.plusDays(7)
                        vm.elegirPeriodo(a, a.plusDays(6))
                    }
                }
            }
            if (vm.hasta != ultimoViernes() || !esSemana) {
                BotonSecundario("Volver a la semana pasada") {
                    val v = ultimoViernes()
                    vm.elegirPeriodo(v.minusDays(6), v)
                }
            }
            BotonSecundario("Elegir otras fechas") { otras = true }
            Error(vm.error)
            BotonPrincipal(if (vm.ocupado) "Cargando…" else "Ver lista", activo = !vm.ocupado) { vm.verLista() }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (otras) {
        val limite = hoy.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val estado = rememberDateRangePickerState(
            initialSelectedStartDateMillis = vm.desde.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = vm.hasta.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = (hoy.year - 1)..hoy.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= limite
            },
        )
        DatePickerDialog(
            onDismissRequest = { otras = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val a = estado.selectedStartDateMillis
                        val b = estado.selectedEndDateMillis ?: a
                        if (a != null && b != null) vm.elegirPeriodo(diaUTC(a), diaUTC(b))
                        otras = false
                    },
                    enabled = estado.selectedStartDateMillis != null,
                ) { Text("Usar estas fechas", fontSize = 17.sp) }
            },
            dismissButton = { TextButton(onClick = { otras = false }) { Text("Cancelar", fontSize = 17.sp, color = C.suave) } },
        ) {
            DateRangePicker(
                state = estado,
                title = { Text("Del primer al último día", Modifier.padding(start = 24.dp, top = 16.dp), fontSize = 18.sp) },
                showModeToggle = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun diaUTC(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
private fun Flecha(texto: String, descripcion: String, activo: Boolean, alTocar: () -> Unit) {
    OutlinedButton(
        onClick = alTocar, enabled = activo, shape = Control,
        modifier = Modifier.size(56.dp).semantics { contentDescription = descripcion },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) { Text(texto, fontSize = 30.sp, color = if (activo) C.tinta else C.renglon) }
}

// ---------- Lista ----------

@Composable
internal fun Lista(vm: CobroViewModel) {
    val l = vm.lista ?: return
    Column(Modifier.fillMaxSize()) {
        Encabezado(vm)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(periodoTexto(l.desde, l.hasta), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.cambiarPeriodo() }) { Text("Cambiar", fontSize = 17.sp, color = C.tinta) }
                }
            }
            item { Resumen(vm) }
            item { Filtros(vm) }
            item { Error(vm.error) }
            val filas = vm.filasVisibles()
            if (l.filasCount == 0) {
                item {
                    Hoja {
                        Text("Nadie generó cuotas en este periodo", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = C.tinta)
                        Text("Ni viajes por la app, ni de la calle, ni cotizaciones. Elige otras fechas.", fontSize = 17.sp, color = C.suave)
                    }
                }
            } else if (filas.isEmpty()) {
                item {
                    Text(
                        if (vm.filtro == Filtro.Deben) "Todos pagaron en este periodo." else "Nadie ha pagado todavía en este periodo.",
                        fontSize = 18.sp, color = C.suave, modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
            items(filas, key = { it.conductorId }) { f -> Renglon(f, vm.trabajando == f.conductorId) { vm.abrir(f) } }
            item {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { vm.imprimirLista() }, enabled = !vm.imprimiendo && l.filasCount > 0, shape = Control, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text(if (vm.imprimiendo) "Imprimiendo…" else "Imprimir lista", fontSize = 17.sp, color = C.tinta)
                    }
                    OutlinedButton(onClick = { vm.recargar() }, enabled = !vm.ocupado, shape = Control, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text(if (vm.ocupado) "Actualizando…" else "Actualizar", fontSize = 17.sp, color = C.tinta)
                    }
                }
                LineaImpresora(vm)
            }
        }
    }
    DialogoImpresora(vm)
}

@Composable
internal fun Resumen(vm: CobroViewModel) {
    val l = vm.lista ?: return
    Hoja {
        Row {
            Cifra("Total", pesos(l.total), C.tinta, Modifier.weight(1f))
            Cifra("Cobrado", pesos(l.cobrado), C.bien, Modifier.weight(1f))
            Cifra("Por cobrar", pesos(l.pendiente), if (l.pendiente > 0.004) C.mal else C.bien, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Cifra(etiqueta: String, valor: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(etiqueta, fontSize = 15.sp, color = C.suave)
        Text(valor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Filtros(vm: CobroViewModel) {
    val l = vm.lista ?: return
    Row(Modifier.fillMaxWidth().border(1.dp, C.renglon, Control), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
        Filtro.entries.forEach { f ->
            val n = when (f) { Filtro.Todos -> l.filasCount; Filtro.Deben -> l.deben; Filtro.Pagaron -> l.pagaron }
            val sel = vm.filtro == f
            Box(
                Modifier.weight(1f).background(if (sel) C.tinta else Color.Transparent, Control)
                    .clickable(role = Role.Tab) { vm.filtro = f }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("${f.texto} $n", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else C.tinta) }
        }
    }
}

@Composable
internal fun Renglon(f: FilaCobro, trabajando: Boolean, alTocar: () -> Unit) {
    val t = tono(f)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(t.fondo, Control).clickable(onClick = alTocar)
            .semantics(mergeDescendants = true) {},
    ) {
        Box(Modifier.width(8.dp).fillMaxHeight().background(t.color, RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)))
        Row(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val q = quien(f)
                if (f.movil > 0 && f.clave > 0) Text(q, fontFamily = Mono, fontSize = 28.sp, color = C.tinta)
                else Text(q, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = C.tinta, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(conteo(f), fontSize = 15.sp, color = C.suave)
                if (f.suspendido) Text("Suspendido", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = C.mal)
            }
            if (trabajando) {
                CircularProgressIndicator(Modifier.size(22.dp), color = C.tinta, strokeWidth = 3.dp)
                Spacer(Modifier.width(10.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(pesos(f.total), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
                Text(t.texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = t.color)
            }
        }
    }
}

private fun conteo(f: FilaCobro): String =
    "App ${f.viajesApp} · Calle ${f.viajesCalle} · Cotiz. ${f.cotizaciones}"

// ---------- Detalle ----------

@Composable
internal fun Detalle(vm: CobroViewModel, id: String) {
    val f = vm.fila(id)
    if (f == null) {
        vm.volverALista()
        return
    }
    Column(Modifier.fillMaxSize()) {
        Encabezado(vm)
        DetalleContenido(vm, f)
    }
    DialogoImpresora(vm)
}

@Composable
internal fun DetalleContenido(vm: CobroViewModel, f: FilaCobro) {
    var confirmar by remember { mutableStateOf<Confirmar?>(null) }
    var imprimir by remember { mutableStateOf(vm.elegida != null) }
    val l = vm.lista
    val ocupado = vm.trabajando != null
    val t = tono(f)
    val q = quien(f)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = { vm.volverALista() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text("‹ Lista", fontSize = 18.sp, color = C.tinta)
        }
        Column {
            if (f.movil > 0 && f.clave > 0) Text(q, fontFamily = Mono, fontSize = 44.sp, color = C.tinta)
            else Text(q, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
            if (l != null) Text(periodoTexto(l.desde, l.hasta), fontSize = 17.sp, color = C.suave)
        }
        Etiqueta(t.texto, t.color, t.fondo)
        Error(vm.error)

        Hoja {
            Partida("Viajes por la app", f.viajesApp, f.importeApp)
            Partida("Viajes de la calle", f.viajesCalle, f.importeCalle)
            Partida("Cotizaciones sin viaje", f.cotizaciones, f.importeCotizaciones)
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(C.renglon))
            Suma("Total del periodo", pesos(f.total), C.tinta, fuerte = true)
            if (f.pagado > 0.004) Suma("Ya pagó", pesos(f.pagado), C.bien)
            if (f.pendiente > 0.004) Suma("Por cobrar", pesos(f.pendiente), C.mal, fuerte = true)
        }

        if (f.pendiente > 0.004 && l != null) {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { imprimir = !imprimir },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = imprimir, onCheckedChange = { imprimir = it })
                Text("Imprimir recibo al cobrar", fontSize = 18.sp, color = C.tinta)
            }
            BotonPrincipal(if (vm.trabajando == f.conductorId) "Cobrando…" else "Cobrar ${pesos(f.pendiente)}", activo = !ocupado) {
                confirmar = Confirmar(
                    "¿Cobrar a $q?",
                    "${periodoTexto(l.desde, l.hasta)}: ${pesos(f.pendiente)}." + if (imprimir) " Se imprimirá el recibo." else "",
                    "Cobrar ${pesos(f.pendiente)}", false,
                ) { vm.cobrar(f, imprimir) }
            }
        }

        if (f.pagosCount > 0) {
            Text("Pagos", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
            f.pagosList.forEach { p ->
                Pago(p, ocupado = ocupado, imprimiendo = vm.imprimiendo, imprimir = { vm.imprimirRecibo(f, p, reimpresion = true) }) {
                    confirmar = Confirmar(
                        "¿Deshacer el pago ${p.folio}?",
                        "${pesos(p.total)} de $q vuelve a quedar por cobrar.", "Deshacer", true,
                    ) { vm.deshacer(f, p) }
                }
            }
        }

        Hoja {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (f.suspendido) "Suspendido" else "Recibe viajes", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = if (f.suspendido) C.mal else C.bien)
                    Text(if (f.suspendido) "No le llegan ofertas de viaje." else "Le llegan ofertas de viaje.", fontSize = 16.sp, color = C.suave)
                }
                Switch(
                    checked = !f.suspendido,
                    enabled = !ocupado,
                    onCheckedChange = { recibe ->
                        if (recibe) vm.suspender(f, false)
                        else confirmar = Confirmar("¿Suspender a $q?", "No recibirá ofertas de viaje hasta que lo actives.", "Suspender", true) { vm.suspender(f, true) }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White, checkedTrackColor = C.bien,
                        uncheckedThumbColor = Color.White, uncheckedTrackColor = C.mal, uncheckedBorderColor = C.mal,
                    ),
                    modifier = Modifier.semantics { contentDescription = if (f.suspendido) "Suspendido. Toca para activar" else "Activo. Toca para suspender" },
                )
            }
        }
        LineaImpresora(vm)
        Spacer(Modifier.height(80.dp))
    }

    confirmar?.let { k ->
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text(k.titulo, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) },
            text = { Text(k.texto, fontSize = 18.sp) },
            confirmButton = {
                Button(
                    onClick = { confirmar = null; k.accion() },
                    colors = ButtonDefaults.buttonColors(containerColor = if (k.peligro) C.mal else C.tinta),
                    shape = Control,
                ) { Text(k.boton, fontSize = 18.sp) }
            },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("No", fontSize = 18.sp, color = C.suave) } },
        )
    }
}

@Composable
private fun Partida(nombre: String, n: Int, importe: Double) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nombre, fontSize = 17.sp, color = C.tinta, modifier = Modifier.weight(1f))
        Text("$n", fontSize = 17.sp, color = C.suave, modifier = Modifier.width(44.dp), textAlign = TextAlign.End)
        Text(pesos(importe), fontSize = 17.sp, color = C.tinta, modifier = Modifier.width(110.dp), textAlign = TextAlign.End)
    }
}

@Composable
private fun Suma(nombre: String, valor: String, color: Color, fuerte: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nombre, fontSize = if (fuerte) 19.sp else 17.sp, fontWeight = if (fuerte) FontWeight.Bold else FontWeight.Normal, color = C.tinta, modifier = Modifier.weight(1f))
        Text(valor, fontSize = if (fuerte) 22.sp else 18.sp, fontWeight = FontWeight.ExtraBold, color = color)
    }
}

private val horaPago = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale("es", "MX"))

@Composable
private fun Pago(p: PagoCobro, ocupado: Boolean, imprimiendo: Boolean, imprimir: () -> Unit, deshacer: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(C.bienFondo, Control).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Folio ${p.folio}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.tinta)
                Text(
                    Instant.ofEpochSecond(p.pagadoEn).atZone(zonaMX).format(horaPago).replace(".", "") +
                        if (p.cobradoPor.isNotBlank()) " · ${p.cobradoPor}" else "",
                    fontSize = 15.sp, color = C.suave,
                )
                Text("Cubre ${periodoTexto(p.desde, p.hasta)}", fontSize = 15.sp, color = C.suave)
            }
            Text(pesos(p.total), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = C.bien)
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = imprimir, enabled = !imprimiendo) { Text(if (imprimiendo) "Imprimiendo…" else "Imprimir recibo", fontSize = 16.sp, color = C.tinta) }
            TextButton(onClick = deshacer, enabled = !ocupado) { Text("Deshacer", fontSize = 16.sp, color = C.mal) }
        }
    }
}

// ---------- Impresora ----------

@Composable
private fun LineaImpresora(vm: CobroViewModel) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Impresora: " + (vm.elegida?.nombre ?: "sin elegir"),
            fontSize = 15.sp, color = C.suave, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = { vm.eligiendoImpresora = true }) { Text(if (vm.elegida == null) "Elegir" else "Cambiar", fontSize = 16.sp, color = C.tinta) }
    }
}

@Composable
internal fun DialogoImpresora(vm: CobroViewModel) {
    if (vm.porImprimir == null && !vm.eligiendoImpresora) return
    val contexto = LocalContext.current
    // Se vuelve a leer el estado del Bluetooth al cambiar este número.
    var revisar by remember { mutableIntStateOf(0) }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { revisar++ }
    val cerrar = { vm.porImprimir = null; vm.eligiendoImpresora = false }
    val falta = remember(revisar) { vm.impresora.faltaPermiso() }
    val encendido = remember(revisar) { vm.impresora.encendido() }
    val lista = remember(revisar) { vm.impresora.emparejadas() }
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("Impresora de tickets", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    !vm.impresora.hayBluetooth() -> Text("Este teléfono no tiene Bluetooth.", fontSize = 18.sp)
                    falta -> {
                        Text("Para imprimir, la app necesita permiso para conectarse a la impresora por Bluetooth.", fontSize = 18.sp)
                        BotonPrincipal("Dar permiso") {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) permiso.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                        Text("Si lo negaste antes, actívalo en Ajustes › Apps › Taxi Plus Cobro › Permisos.", fontSize = 15.sp, color = C.suave)
                    }
                    !encendido -> {
                        Text("Enciende el Bluetooth del teléfono.", fontSize = 18.sp)
                        BotonSecundario("Ya lo encendí") { revisar++ }
                    }
                    lista.isEmpty() -> {
                        Text("No hay impresoras emparejadas. Enciende la impresora y emparéjala en Ajustes › Bluetooth del teléfono; luego vuelve aquí.", fontSize = 18.sp)
                        BotonSecundario("Abrir ajustes de Bluetooth") {
                            try { contexto.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (_: ActivityNotFoundException) {}
                        }
                        BotonSecundario("Buscar de nuevo") { revisar++ }
                    }
                    else -> {
                        Text("Elige la impresora. Se quedará guardada para los siguientes recibos.", fontSize = 17.sp, color = C.suave)
                        lista.forEach { e ->
                            Row(
                                Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { vm.guardarImpresora(e) }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = vm.elegida?.direccion == e.direccion, onClick = { vm.guardarImpresora(e) })
                                Column {
                                    Text(e.nombre, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.tinta)
                                    Text(e.direccion, fontSize = 13.sp, color = C.suave, fontFamily = Mono)
                                }
                            }
                        }
                        TextButton(onClick = { revisar++ }) { Text("Buscar de nuevo", fontSize = 16.sp, color = C.tinta) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar", fontSize = 18.sp, color = C.suave) } },
    )
}
