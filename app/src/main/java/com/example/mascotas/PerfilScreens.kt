package com.example.mascotas

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/** Botón que abre un calendario. Solo permite fechas hasta hoy. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorFecha(fecha: LocalDate?, etiqueta: String, onCambio: (LocalDate) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth()) {
        Text(fecha?.format(FORMATO) ?: etiqueta)
    }
    if (abierto) {
        val hoyMillis = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = fecha?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= hoyMillis
            }
        )
        DatePickerDialog(
            onDismissRequest = { abierto = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let {
                        onCambio(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    abierto = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { abierto = false }) { Text("Cancelar") } }
        ) { DatePicker(state = estado) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaPerfil(vm: PetViewModel, id: Long) {
    val pet by remember(id) { vm.mascota(id) }.collectAsState(initial = null)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Perfil") },
                navigationIcon = {
                    IconButton(onClick = { vm.pantalla = Pantalla.Lista }) { Icon(Icons.Default.ArrowBack, "Volver") }
                }
            )
        }
    ) { padding ->
        pet?.let { p ->
            Column(
                Modifier.padding(padding).padding(24.dp).fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Avatar(p.fotoPath?.let { File(it) }, 140.dp)
                Text(p.nombre, style = MaterialTheme.typography.headlineMedium)
                p.edadTexto()?.let { Text(it, style = MaterialTheme.typography.bodyLarge) } // sin datos: no se muestra nada
                Spacer(Modifier.height(16.dp))
                TipoRegistro.entries.forEach { tipo ->
                    FilledTonalButton(
                        onClick = { vm.pantalla = Pantalla.Registros(p.id, tipo) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(tipo.titulo) }
                }
            }
        }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaRegistros(vm: PetViewModel, petId: Long, tipo: TipoRegistro) {
    val lista by remember(petId, tipo) { vm.registros(petId, tipo) }.collectAsState(initial = emptyList())
    var agregando by remember { mutableStateOf(false) }
    var aBorrar by remember { mutableStateOf<Registro?>(null) }
    val contexto = LocalContext.current
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tipo.titulo) },
                navigationIcon = {
                    IconButton(onClick = { vm.pantalla = Pantalla.Perfil(petId) }) { Icon(Icons.Default.ArrowBack, "Volver") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { agregando = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = {
                    Text(
                        when (tipo) {
                            TipoRegistro.VISITA_VETERINARIO -> "Agregar visita"
                            TipoRegistro.VACUNA_ANTIRRABICA -> "Agregar vacuna"
                            else -> "Agregar fecha"
                        }
                    )
                }
            )
        }
    ) { padding ->
        if (lista.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Todavía no hay registros")
            }
        } else {
            LazyColumn(
                Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(lista, key = { it.id }) { r ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(LocalDate.ofEpochDay(r.fechaEpochDay).format(FORMATO), style = MaterialTheme.typography.titleMedium)
                                r.descripcion?.let { Text(it) }
                                if (tipo == TipoRegistro.PIPETA) {
                                    Text(
                                        "Aviso: ${LocalDate.ofEpochDay(r.fechaEpochDay).plusMonths(1).format(FORMATO)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            IconButton(onClick = { aBorrar = r }) { Icon(Icons.Default.Delete, "Eliminar") }
                        }
                    }
                }
            }
        }
    }

    if (agregando) {
        var fecha by remember { mutableStateOf(LocalDate.now()) }
        var motivo by remember { mutableStateOf("") }
        val esVisita = tipo == TipoRegistro.VISITA_VETERINARIO
        val pideTexto = esVisita || tipo == TipoRegistro.VACUNA_ANTIRRABICA // visita: motivo; vacuna: nombre
        AlertDialog(
            onDismissRequest = { agregando = false },
            title = { Text(tipo.titulo) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SelectorFecha(fecha, "Elegir fecha") { fecha = it }
                    if (tipo == TipoRegistro.PIPETA) {
                        Text("Un mes después te va a llegar una notificación para colocar la pipeta de nuevo.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (pideTexto) {
                        OutlinedTextField(
                            value = motivo, onValueChange = { motivo = it },
                            label = { Text(if (esVisita) "Motivo de la visita" else "Nombre de la vacuna") },
                            minLines = if (esVisita) 2 else 1,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        // Android 13+ pide permiso para mostrar notificaciones
                        if (tipo == TipoRegistro.PIPETA && Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) pedirPermiso.launch(Manifest.permission.POST_NOTIFICATIONS)
                        vm.guardarRegistro(petId, tipo, fecha, motivo)
                        agregando = false
                    },
                    enabled = !pideTexto || motivo.isNotBlank()
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { agregando = false }) { Text("Cancelar") } }
        )
    }

    aBorrar?.let { r ->
        AlertDialog(
            onDismissRequest = { aBorrar = null },
            title = { Text("¿Eliminar registro?") },
            text = { Text("Registro del ${LocalDate.ofEpochDay(r.fechaEpochDay).format(FORMATO)}") },
            confirmButton = { TextButton(onClick = { vm.borrarRegistro(r); aBorrar = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { aBorrar = null }) { Text("Cancelar") } }
        )
    }
}