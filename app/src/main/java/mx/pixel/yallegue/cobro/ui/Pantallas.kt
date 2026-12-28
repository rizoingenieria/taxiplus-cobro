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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val Redondo = RoundedCornerShape(14.dp)
internal val Control = RoundedCornerShape(10.dp)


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
            Pantalla.Periodo -> Periodo(vm)
            Pantalla.Lista -> Lista(vm)
            is Pantalla.Detalle -> Detalle(vm, p.conductorId)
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

// ---------- Piezas ----------

internal object MaterialTheme3 {
    val titulo = TextStyle(fontFamily = Letra, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
}

@Composable
internal fun Hoja(contenido: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(C.hoja, Redondo).border(1.dp, C.renglon, Redondo).padding(18.dp),
    ) { contenido() }
}

@Composable
internal fun Etiqueta(texto: String, color: Color, fondo: Color) {
    Row(Modifier.background(fondo, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(color, RoundedCornerShape(50)))
        Spacer(Modifier.width(8.dp))
        Text(texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
internal fun Campo(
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
internal fun Error(texto: String?) {
    if (texto.isNullOrBlank()) return
    Text(
        texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = C.mal,
        modifier = Modifier.fillMaxWidth().background(C.malFondo, Control).padding(12.dp),
    )
}

@Composable
internal fun BotonPrincipal(texto: String, activo: Boolean = true, alTocar: () -> Unit) {
    Button(
        onClick = alTocar, enabled = activo, shape = Control,
        colors = ButtonDefaults.buttonColors(containerColor = C.tinta, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
    ) { Text(texto, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

@Composable
internal fun BotonSecundario(texto: String, alTocar: () -> Unit) {
    OutlinedButton(onClick = alTocar, shape = Control, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(texto, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.tinta)
    }
}

internal fun fecha(segundos: Long): String =
    SimpleDateFormat("d MMM", Locale("es", "MX")).format(Date(segundos * 1000)).replace(".", "")
