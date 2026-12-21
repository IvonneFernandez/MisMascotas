package com.example.mascotas

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import java.io.File
import java.time.LocalDate
import java.time.Period

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: PetViewModel = viewModel()
            val oscuro = vm.modoOscuro ?: isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (oscuro) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { RaizApp(vm) }
            }
        }
    }
}

private val VioletaClaro = Color(0xFFA78BFA)      // logo en modo claro
private val VioletaClaroOscuro = Color(0xFFC4B5FD) // logo en modo oscuro

/** Muestra la pantalla de inicio 2 segundos y después la app. */
@Composable
fun RaizApp(vm: PetViewModel) {
    var mostrarInicio by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(2000)
        mostrarInicio = false
    }
    if (mostrarInicio) PantallaInicio() else AppMascotas(vm)
}

@Composable
fun PantallaInicio() {
    val oscuro = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_huella),
            contentDescription = null,
            modifier = Modifier.size(140.dp),
            tint = if (oscuro) VioletaClaroOscuro else VioletaClaro
        )
        Spacer(Modifier.height(16.dp))
        Text("Mis mascotas", style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
fun AppMascotas(vm: PetViewModel) {
    val mascotas by vm.mascotas.collectAsState()

    when (val p = vm.pantalla) {
        Pantalla.Lista -> PantallaLista(
            mascotas,
            onAgregar = { vm.pantalla = Pantalla.Agregar },
            onAbrir = { vm.pantalla = Pantalla.Perfil(it.id) },
            onEditar = { vm.pantalla = Pantalla.Editar(it.id) },
            onEliminar = { vm.borrarMascota(it) },
            onConfig = { vm.pantalla = Pantalla.Config }
        )
        Pantalla.Config -> {
            BackHandler { vm.pantalla = Pantalla.Lista }
            PantallaConfig(vm)
        }
        Pantalla.Agregar -> {
            BackHandler { vm.pantalla = Pantalla.Lista }
            FormularioMascota(
                titulo = "Agregar mascota", inicial = null,
                onVolver = { vm.pantalla = Pantalla.Lista },
                onGuardar = { nombre, sexo, tipo, foto, nac, aprox ->
                    vm.guardar(nombre, sexo, tipo, foto, nac, aprox)
                    vm.pantalla = Pantalla.Lista
                }
            )
        }
        is Pantalla.Editar -> {
            BackHandler { vm.pantalla = Pantalla.Lista }
            val pet by remember(p.id) { vm.mascota(p.id) }.collectAsState(initial = null)
            pet?.let { actual ->
                FormularioMascota(
                    titulo = "Editar mascota", inicial = actual,
                    onVolver = { vm.pantalla = Pantalla.Lista },
                    onGuardar = { nombre, sexo, tipo, foto, nac, aprox ->
                        vm.actualizar(actual, nombre, sexo, tipo, foto, nac, aprox)
                        vm.pantalla = Pantalla.Lista
                    }
                )
            }
        }
        is Pantalla.Perfil -> {
            BackHandler { vm.pantalla = Pantalla.Lista }
            PantallaPerfil(vm, p.id)
        }
        is Pantalla.Registros -> {
            BackHandler { vm.pantalla = Pantalla.Perfil(p.id) }
            PantallaRegistros(vm, p.id, p.tipo)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaLista(
    mascotas: List<Pet>,
    onAgregar: () -> Unit,
    onAbrir: (Pet) -> Unit,
    onEditar: (Pet) -> Unit,
    onEliminar: (Pet) -> Unit,
    onConfig: () -> Unit
) {
    var aBorrar by remember { mutableStateOf<Pet?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mis mascotas") },
                actions = { IconButton(onClick = onConfig) { Icon(Icons.Default.Settings, "Configuración") } }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAgregar,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Agregar mascota") }
            )
        }
    ) { padding ->
        if (mascotas.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Todavía no agregaste ninguna mascota")
            }
        } else {
            LazyColumn(
                Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(mascotas, key = { it.id }) { pet ->
                    val colorTarjeta = MaterialTheme.colorScheme.surfaceVariant
                    Card(
                        Modifier.fillMaxWidth().clickable { onAbrir(pet) },
                        colors = CardDefaults.cardColors(containerColor = colorTarjeta)
                    ) {
                        Row(
                            Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Avatar(pet.fotoPath?.let { File(it) }, 64.dp)
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pet.nombre, style = MaterialTheme.typography.titleMedium)
                                Text("${pet.tipo.etiqueta} · ${pet.sexo.etiqueta}")
                            }
                            IconButton(
                                onClick = { onEditar(pet) },
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                                    .background(colorTarjeta)
                                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            ) {
                                Icon(
                                    Icons.Default.Edit, "Editar ${pet.nombre}", Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            IconButton(
                                onClick = { aBorrar = pet },
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                                    .background(colorTarjeta)
                                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            ) {
                                Icon(
                                    Icons.Default.Delete, "Eliminar ${pet.nombre}", Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    aBorrar?.let { pet ->
        AlertDialog(
            onDismissRequest = { aBorrar = null },
            title = { Text("¿Eliminar a ${pet.nombre}?") },
            text = { Text("Se borrarán también todos sus registros y recordatorios. Esta acción no se puede deshacer.") },
            confirmButton = { TextButton(onClick = { onEliminar(pet); aBorrar = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { aBorrar = null }) { Text("Cancelar") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaConfig(vm: PetViewModel) {
    val oscuro = vm.modoOscuro ?: isSystemInDarkTheme()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configuración") },
                navigationIcon = {
                    IconButton(onClick = { vm.pantalla = Pantalla.Lista }) { Icon(Icons.Default.ArrowBack, "Volver") }
                }
            )
        }
    ) { padding ->
        Row(
            Modifier.padding(padding).padding(horizontal = 24.dp, vertical = 16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Modo oscuro", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = oscuro, onCheckedChange = { vm.cambiarModoOscuro(it) })
        }
    }
}

@Composable
fun Avatar(modelo: Any?, tamano: Dp) {
    Box(Modifier.size(tamano).clip(CircleShape), contentAlignment = Alignment.Center) {
        if (modelo != null) {
            AsyncImage(modelo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.secondaryContainer) {
                Icon(Icons.Default.Pets, null, Modifier.padding(tamano / 4))
            }
        }
    }
}

private enum class Nacimiento { FECHA, APROX }

/** Sirve para agregar (inicial = null) y para editar una mascota existente. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormularioMascota(
    titulo: String,
    inicial: Pet?,
    onVolver: () -> Unit,
    onGuardar: (String, Sexo, TipoAnimal, Uri?, LocalDate?, Boolean) -> Unit
) {
    val nacInicial = inicial?.nacimientoEpochDay?.let { LocalDate.ofEpochDay(it) }
    val edadInicial = nacInicial?.let { Period.between(it, LocalDate.now()) }
    val eraAprox = inicial?.nacimientoAproximado == true

    var nombre by remember { mutableStateOf(inicial?.nombre ?: "") }
    var sexo by remember { mutableStateOf(inicial?.sexo ?: Sexo.MACHO) }
    var tipo by remember { mutableStateOf(inicial?.tipo ?: TipoAnimal.PERRO) }
    var foto by remember { mutableStateOf<Uri?>(null) } // solo si se elige una nueva
    var modo by remember {
        mutableStateOf<Nacimiento?>(
            when { nacInicial == null -> null; eraAprox -> Nacimiento.APROX; else -> Nacimiento.FECHA }
        )
    }
    var fecha by remember { mutableStateOf(if (eraAprox) null else nacInicial) }
    var anios by remember { mutableStateOf(if (eraAprox) edadInicial?.years?.takeIf { it > 0 }?.toString() ?: "" else "") }
    var meses by remember { mutableStateOf(if (eraAprox) edadInicial?.months?.takeIf { it > 0 }?.toString() ?: "" else "") }

    val selector = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { foto = it ?: foto }
    val modeloFoto: Any? = foto ?: inicial?.fotoPath?.let { File(it) }

    // La edad es opcional: sin datos, el nacimiento queda en null
    val nacimiento: LocalDate? = when (modo) {
        Nacimiento.FECHA -> fecha
        Nacimiento.APROX -> {
            val a = anios.toIntOrNull() ?: 0
            val m = meses.toIntOrNull() ?: 0
            if (a + m > 0) LocalDate.now().minusYears(a.toLong()).minusMonths(m.toLong()) else null
        }
        null -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = { IconButton(onClick = onVolver) { Icon(Icons.Default.ArrowBack, "Volver") } }
            )
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(24.dp).fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(
                Modifier.size(120.dp).clip(CircleShape).clickable {
                    selector.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                contentAlignment = Alignment.Center
            ) {
                if (modeloFoto != null) {
                    AsyncImage(modeloFoto, "Foto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Icon(Icons.Default.AddAPhoto, "Agregar foto", Modifier.padding(36.dp))
                    }
                }
            }

            OutlinedTextField(
                value = nombre, onValueChange = { nombre = it },
                label = { Text("Nombre") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sexo", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Sexo.entries.forEach {
                        FilterChip(selected = sexo == it, onClick = { sexo = it }, label = { Text(it.etiqueta) })
                    }
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tipo de animal", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TipoAnimal.entries.forEach {
                        FilterChip(selected = tipo == it, onClick = { tipo = it }, label = { Text(it.etiqueta) })
                    }
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Edad (opcional)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = modo == Nacimiento.FECHA,
                        onClick = { modo = if (modo == Nacimiento.FECHA) null else Nacimiento.FECHA },
                        label = { Text("Fecha de nacimiento") }
                    )
                    FilterChip(
                        selected = modo == Nacimiento.APROX,
                        onClick = { modo = if (modo == Nacimiento.APROX) null else Nacimiento.APROX },
                        label = { Text("Edad aproximada") }
                    )
                }
                when (modo) {
                    Nacimiento.FECHA -> SelectorFecha(fecha, "Elegir fecha de nacimiento") { fecha = it }
                    Nacimiento.APROX -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = anios, onValueChange = { anios = it.filter(Char::isDigit).take(2) },
                            label = { Text("Años") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = meses, onValueChange = { meses = it.filter(Char::isDigit).take(2) },
                            label = { Text("Meses") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    null -> {}
                }
            }

            Button(
                onClick = { onGuardar(nombre, sexo, tipo, foto, nacimiento, modo == Nacimiento.APROX && nacimiento != null) },
                enabled = nombre.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Guardar") }
        }
    }
}