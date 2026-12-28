# Taxi Plus Cobro

APK para la cobradora (rol «Cobranza»). Detalle del cobro en `docs/cobro.md` de taxiplus-plataforma.

1. Entra con usuario, contraseña y código de 6 dígitos.
2. Elige el periodo: por omisión la semana pasada, de sábado a viernes; flechas para otras semanas o «Elegir otras fechas».
3. Lista ordenada por móvil y clave (sin móvil-clave: por nombre, al final). Verde = pagó, rojo = no ha pagado, ámbar = pagó una parte.
   Cuenta los viajes pedidos por la app, los de la calle (cotización que se volvió viaje, se cobra como viaje) y las cotizaciones que no se volvieron viaje.
4. En cada conductor: cobrar lo pendiente del periodo, imprimir el recibo (opcional), deshacer un pago, suspender o activar.
5. Al salir, opción (desmarcada) de suspender a los que no pagaron el periodo.

## Impresora

Cualquier impresora de tickets de 80 mm compatible con Epson (ESC/POS) por Bluetooth. Se empareja una vez en Ajustes › Bluetooth del teléfono; la app la elige de la lista y la recuerda.

## Compilar (Mac)

Android Studio › abrir la carpeta › JVM 21. Versión en `app/build.gradle.kts`.
