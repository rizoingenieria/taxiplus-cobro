package mx.pixel.yallegue.cobro.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.pixel.yallegue.cobro.R
import mx.pixel.yallegue.proto.v1.ClaveCobro
import mx.pixel.yallegue.proto.v1.SemanaCobro
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Redondo = RoundedCornerShape(14.dp)
private val Control = RoundedCornerShape(10.dp)

/** Una confirmación pendiente antes de cobrar, suspender o deshacer. */
internal data class Confirmar(val titulo: String, val texto: String, val boton: String, val peligro: Boolean, val accion: () -> Unit)

@Composable
fun App(vm: CobroViewModel) {
    val avisos = remember { SnackbarHostState() }
    LaunchedEffect(vm.aviso) {
        vm.aviso?.let {
            avisos.showSnackbar(it)
            vm.aviso = null
        }
    }
    Box(Modifier.fillMaxSize().background(C.fondo).statusBarsPadding().imePadding()) {
        when (val p = vm.pantalla) {
            Pantalla.Cargando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.tinta) }
            Pantalla.Entrar -> Entrar(vm)
            is Pantalla.Alta -> CodigoSeisDigitos(vm, alta = p)
            is Pantalla.Codigo -> CodigoSeisDigitos(vm, alta = null)
            Pantalla.Cobrar -> Cobrar(vm)
        }
        SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).padding(16.dp)) {
            Snackbar(containerColor = C.tinta, contentColor = Color.White) { Text(it.visuals.message, fontSize = 18.sp) }
        }
    }
}

// ---------- Entrar ----------

@Composable
private fun Entrar(vm: CobroViewModel) {
    var usuario by remember { mutableStateOf(vm.usuario) }
    var password by remember { mutableStateOf("") }
    val foco = LocalFocusManager.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Image(painterResource(R.drawable.marca_logo), contentDescription = null, modifier = Modifier.size(72.dp))
        Text("Cobro a conductores", style = TextStyle(fontFamily = Letra, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta))
        Text("Entra con el usuario de cobranza que te dieron en la central.", fontSize = 18.sp, color = C.suave)
        Campo("Usuario", usuario, { usuario = it.trim() }, KeyboardOptions(imeAction = ImeAction.Next))
        Campo(
            "Contraseña", password, { password = it },
            KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            secreto = true,
            alTerminar = { foco.clearFocus(); if (usuario.isNotBlank() && password.isNotEmpty()) vm.entrar(usuario, password) },
        )
        Error(vm.error)
        BotonPrincipal(if (vm.ocupado) "Entrando…" else "Entrar", activo = !vm.ocupado && usuario.isNotBlank() && password.isNotEmpty()) {
            foco.clearFocus()
            vm.entrar(usuario, password)
        }
    }
}

// ---------- Código de 6 dígitos (2FA) ----------

@Composable
private fun CodigoSeisDigitos(vm: CobroViewModel, alta: Pantalla.Alta?) {
    var codigo by remember { mutableStateOf("") }
    var sinApp by remember { mutableStateOf(false) }
    val contexto = LocalContext.current
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (alta == null) foco.requestFocus() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(if (alta != null) "Activa tu código de seguridad" else "Código de seguridad", style = MaterialTheme3.titulo)
        if (alta != null) {
            Text(
                "Es la primera vez que entras. Agrega esta cuenta a tu app de autenticación (por ejemplo, Google Authenticator); " +
                    "ahí verás un código de 6 dígitos que cambia cada 30 segundos.",
                fontSize = 18.sp, color = C.suave,
            )
            BotonSecundario("Abrir la app de autenticación") {
                try {
                    contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(alta.uri)))
                } catch (_: ActivityNotFoundException) {
                    sinApp = true
                }
            }
            if (sinApp) {
                Text("No hay una app de autenticación en este celular. Instala «Google Authenticator» desde Play Store y vuelve a tocar el botón.", fontSize = 17.sp, color = C.mal)
            }
            Text("Si prefieres escribirla a mano, la clave de configuración es:", fontSize = 17.sp, color = C.suave)
            Text(
                alta.secreto.chunked(4).joinToString(" "),
                fontFamily = Mono, fontSize = 20.sp, color = C.tinta,
                modifier = Modifier.fillMaxWidth().background(C.hoja, Control).border(1.dp, C.renglon, Control).padding(14.dp),
            )
        } else {
            Text("Abre tu app de autenticación y escribe el código de 6 dígitos de «YaLlegué Despacho».", fontSize = 18.sp, color = C.suave)
        }
        OutlinedTextField(
            value = codigo,
            onValueChange = { v -> codigo = v.filter(Char::isDigit).take(6); if (codigo.length == 6 && !vm.ocupado) vm.codigo(codigo) },
            label = { Text("Código de 6 dígitos") },
            singleLine = true,
            textStyle = TextStyle(fontFamily = Mono, fontSize = 30.sp, letterSpacing = 6.sp, color = C.tinta),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (codigo.length == 6) vm.codigo(codigo) }),
            modifier = Modifier.fillMaxWidth().focusRequester(foco),
        )
        Error(vm.error)
        BotonPrincipal(if (vm.ocupado) "Revisando…" else "Continuar", activo = !vm.ocupado && codigo.length == 6) { vm.codigo(codigo) }
        TextButton(onClick = { vm.volverAEntrar() }) { Text("Volver", fontSize = 18.sp, color = C.suave) }
    }
}

// ---------- Cobrar ----------

@Composable
private fun Cobrar(vm: CobroViewModel) {
    var confirmar by remember { mutableStateOf<Confirmar?>(null) }
    var salir by remember { mutableStateOf(false) }
    val foco = LocalFocusManager.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.marca_logo), contentDescription = null, modifier = Modifier.size(40.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Cobro a conductores", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
                if (vm.usuario.isNotBlank()) Text(vm.usuario, fontSize = 15.sp, color = C.suave)
            }
            TextButton(onClick = { salir = true }) { Text("Salir", fontSize = 17.sp, color = C.suave) }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = vm.movilTexto,
                onValueChange = { vm.movilTexto = it.filter(Char::isDigit).take(5) },
                label = { Text("Móvil", fontSize = 18.sp) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = Mono, fontSize = 36.sp, color = C.tinta),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { foco.clearFocus(); vm.buscar() }),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { foco.clearFocus(); vm.buscar() },
                enabled = !vm.ocupado && vm.movilTexto.isNotEmpty(),
                shape = Control,
                colors = ButtonDefaults.buttonColors(containerColor = C.tinta),
                modifier = Modifier.height(72.dp),
            ) { Text(if (vm.ocupado) "…" else "Buscar", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(10.dp))
        Error(vm.error)
        val m = vm.movil
        if (m == null) {
            Spacer(Modifier.height(18.dp))
            Text(
                "Escribe el móvil para ver sus claves, lo que debe cada una y activarlas o suspenderlas.",
                fontSize = 18.sp, color = C.suave,
            )
        } else {
            Spacer(Modifier.height(8.dp))
            Text("Móvil ${m.movil}", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
            if (m.numeroEconomico.isNotBlank()) Text("Taxi ${m.numeroEconomico}", fontSize = 16.sp, color = C.suave)
            Spacer(Modifier.height(12.dp))
            if (m.clavesList.isEmpty()) {
                Hoja { Text("Este móvil no tiene conductores con clave.", fontSize = 18.sp, color = C.suave) }
            }
            m.clavesList.forEach { c ->
                TarjetaClave(
                    c, trabajando = vm.trabajando == c.conductorId, ocupado = vm.trabajando != null, pedir = { confirmar = it },
                    suspender = { vm.suspender(c, it) }, pagar = { sem, total -> vm.pagar(c, sem, total) }, deshacer = { vm.deshacer(c, it) },
                )
                Spacer(Modifier.height(14.dp))
            }
        }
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
    if (salir) {
        AlertDialog(
            onDismissRequest = { salir = false },
            title = { Text("¿Salir?", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) },
            text = { Text("Para volver a entrar necesitas tu usuario, tu contraseña y el código de 6 dígitos.", fontSize = 18.sp) },
            confirmButton = { Button(onClick = { salir = false; vm.salir() }, shape = Control) { Text("Salir", fontSize = 18.sp) } },
            dismissButton = { TextButton(onClick = { salir = false }) { Text("Seguir aquí", fontSize = 18.sp, color = C.suave) } },
        )
    }
}

@Composable
internal fun TarjetaClave(
    c: ClaveCobro,
    trabajando: Boolean,
    ocupado: Boolean,
    pedir: (Confirmar) -> Unit,
    suspender: (Boolean) -> Unit,
    pagar: (semanas: List<String>, total: Double) -> Unit,
    deshacer: (semana: String) -> Unit,
) {
    val k = clave(c)
    Hoja {
        // Clave e interruptor
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(k, fontFamily = Mono, fontSize = 38.sp, color = C.tinta, modifier = Modifier.semantics { contentDescription = "Móvil ${c.movil}, clave ${c.clave}" })
            }
            if (trabajando) {
                CircularProgressIndicator(Modifier.size(28.dp), color = C.tinta, strokeWidth = 3.dp)
                Spacer(Modifier.width(12.dp))
            }
            if (c.activo) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Switch(
                        checked = !c.suspendido,
                        enabled = !ocupado,
                        onCheckedChange = { recibe ->
                            if (recibe) suspender(false)
                            else pedir(Confirmar("¿Suspender a $k?", "No recibirá ofertas de viaje hasta que lo actives.", "Suspender", true) { suspender(true) })
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White, checkedTrackColor = C.bien,
                            uncheckedThumbColor = Color.White, uncheckedTrackColor = C.mal, uncheckedBorderColor = C.mal,
                        ),
                        modifier = Modifier.semantics { contentDescription = if (c.suspendido) "Suspendido. Toca para activar" else "Activo. Toca para suspender" },
                    )
                    Text(if (c.suspendido) "Suspendido" else "Activo", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (c.suspendido) C.mal else C.bien)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            !c.activo -> Etiqueta("Dado de baja en el catálogo: no recibe viajes", C.suave, C.fondo)
            c.suspendido -> Etiqueta("No recibe viajes" + (if (c.suspendidoEn > 0) " desde el ${fecha(c.suspendidoEn)}" else ""), C.mal, C.malFondo)
            else -> Etiqueta("Recibe ofertas de viaje", C.bien, C.bienFondo)
        }
        Spacer(Modifier.height(16.dp))

        // Lo que debe
        if (c.debe > 0) {
            Text("Debe", fontSize = 16.sp, color = C.suave)
            Text(pesos(c.debe), fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = C.mal)
            Text(cuenta(c.pendientesCount, "semana sin pagar", "semanas sin pagar"), fontSize = 16.sp, color = C.suave)
            Spacer(Modifier.height(10.dp))
            c.pendientesList.forEach { s ->
                FilaSemana(s) {
                    OutlinedButton(
                        onClick = { pedir(Confirmar("¿Cobrar a $k?", "Semana del ${semanaTexto(s.lunes, s.domingo)}: ${pesos(s.total)}.", "Cobrar ${pesos(s.total)}", false) { pagar(listOf(s.lunes), s.total) }) },
                        enabled = !ocupado, shape = Control,
                    ) { Text("Cobrar", fontSize = 17.sp, color = C.tinta) }
                }
            }
            if (c.pendientesCount > 1) {
                Spacer(Modifier.height(10.dp))
                BotonPrincipal("Cobrar todo · ${pesos(c.debe)}", activo = !ocupado) {
                    pedir(Confirmar("¿Cobrar todo a $k?", "${cuenta(c.pendientesCount, "semana", "semanas")}: ${pesos(c.debe)}.", "Cobrar ${pesos(c.debe)}", false) { pagar(emptyList(), c.debe) })
                }
            }
        } else {
            Text("Al corriente", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = C.bien)
            Text("No debe semanas terminadas.", fontSize = 16.sp, color = C.suave)
        }

        // Semana en curso
        Spacer(Modifier.height(14.dp))
        val e = c.enCurso
        Box(Modifier.fillMaxWidth().background(C.fondo, Control).padding(12.dp)) {
            Column {
                Text("Esta semana · ${semanaTexto(e.lunes, e.domingo)}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = C.tinta)
                Text(
                    "Lleva ${pesos(e.total)} (${cuenta(e.viajes, "viaje", "viajes")}, ${cuenta(e.cotizaciones, "cotización", "cotizaciones")}). Se cobra a partir del lunes.",
                    fontSize = 16.sp, color = C.suave,
                )
            }
        }

        // Pagos recientes
        if (c.pagadasCount > 0) {
            var ver by remember { mutableStateOf(false) }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { ver = !ver }) {
                Text(if (ver) "Ocultar pagos recientes" else "Ver pagos recientes (${c.pagadasCount})", fontSize = 17.sp, color = C.tinta)
            }
            if (ver) {
                c.pagadasList.forEach { s ->
                    FilaSemana(s, pagada = true) {
                        TextButton(
                            onClick = { pedir(Confirmar("¿Deshacer el pago?", "La semana del ${semanaTexto(s.lunes, s.domingo)} (${pesos(s.total)}) vuelve a quedar pendiente para $k.", "Deshacer", true) { deshacer(s.lunes) }) },
                            enabled = !ocupado,
                        ) { Text("Deshacer", fontSize = 16.sp, color = C.mal) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaSemana(s: SemanaCobro, pagada: Boolean = false, accion: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).border(1.dp, C.renglon, Control).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(semanaTexto(s.lunes, s.domingo), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.tinta)
            Text("${cuenta(s.viajes, "viaje", "viajes")} · ${cuenta(s.cotizaciones, "cotización", "cotizaciones")}", fontSize = 15.sp, color = C.suave)
            if (pagada) Text("Pagada el ${fecha(s.pagadoEn)}" + (if (s.cobradoPor.isNotBlank()) " · ${s.cobradoPor}" else ""), fontSize = 15.sp, color = C.bien)
            Text(
                "Plataforma ${pesos(s.plataforma)} + asociación ${pesos(s.asociacion)}",
                fontSize = 14.sp, color = C.suave,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(pesos(s.total), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = if (pagada) C.bien else C.tinta)
            accion()
        }
    }
}

// ---------- Piezas ----------

private object MaterialTheme3 {
    val titulo = TextStyle(fontFamily = Letra, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
}

@Composable
private fun Hoja(contenido: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(C.hoja, Redondo).border(1.dp, C.renglon, Redondo).padding(18.dp),
    ) { contenido() }
}

@Composable
private fun Etiqueta(texto: String, color: Color, fondo: Color) {
    Row(Modifier.background(fondo, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(color, RoundedCornerShape(50)))
        Spacer(Modifier.width(8.dp))
        Text(texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun Campo(
    etiqueta: String,
    valor: String,
    cambio: (String) -> Unit,
    teclado: KeyboardOptions,
    secreto: Boolean = false,
    alTerminar: () -> Unit = {},
) {
    OutlinedTextField(
        value = valor,
        onValueChange = cambio,
        label = { Text(etiqueta, fontSize = 17.sp) },
        singleLine = true,
        textStyle = TextStyle(fontFamily = Letra, fontSize = 20.sp, color = C.tinta),
        visualTransformation = if (secreto) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = teclado,
        keyboardActions = KeyboardActions(onDone = { alTerminar() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Error(texto: String?) {
    if (texto.isNullOrBlank()) return
    Text(
        texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = C.mal,
        modifier = Modifier.fillMaxWidth().background(C.malFondo, Control).padding(12.dp),
    )
}

@Composable
private fun BotonPrincipal(texto: String, activo: Boolean = true, alTocar: () -> Unit) {
    Button(
        onClick = alTocar, enabled = activo, shape = Control,
        colors = ButtonDefaults.buttonColors(containerColor = C.tinta, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
    ) { Text(texto, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

@Composable
private fun BotonSecundario(texto: String, alTocar: () -> Unit) {
    OutlinedButton(onClick = alTocar, shape = Control, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(texto, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.tinta)
    }
}

private fun fecha(segundos: Long): String =
    SimpleDateFormat("d MMM", Locale("es", "MX")).format(Date(segundos * 1000)).replace(".", "")
