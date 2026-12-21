package com.example.mascotas

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

sealed interface Pantalla {
    data object Lista : Pantalla
    data object Agregar : Pantalla
    data object Config : Pantalla
    data class Perfil(val id: Long) : Pantalla
    data class Editar(val id: Long) : Pantalla
    data class Registros(val id: Long, val tipo: TipoRegistro) : Pantalla
}

class PetViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).petDao()
    private val prefs = app.getSharedPreferences("config", Context.MODE_PRIVATE)

    var pantalla by mutableStateOf<Pantalla>(Pantalla.Lista)

    /** null = todavía no eligió: se sigue el modo del sistema */
    var modoOscuro by mutableStateOf<Boolean?>(
        if (prefs.contains("oscuro")) prefs.getBoolean("oscuro", false) else null
    )
        private set

    fun cambiarModoOscuro(activo: Boolean) {
        modoOscuro = activo
        prefs.edit().putBoolean("oscuro", activo).apply()
    }

    val mascotas = dao.todas()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun mascota(id: Long) = dao.mascota(id)
    fun registros(petId: Long, tipo: TipoRegistro) = dao.registros(petId, tipo)

    fun guardar(
        nombre: String, sexo: Sexo, tipo: TipoAnimal, foto: Uri?,
        nacimiento: LocalDate?, aproximado: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val path = foto?.let { copiarFoto(it) }
            dao.insertar(
                Pet(
                    nombre = nombre.trim(), sexo = sexo, tipo = tipo, fotoPath = path,
                    nacimientoEpochDay = nacimiento?.toEpochDay(), nacimientoAproximado = aproximado
                )
            )
        }
    }

    fun actualizar(
        original: Pet, nombre: String, sexo: Sexo, tipo: TipoAnimal, fotoNueva: Uri?,
        nacimiento: LocalDate?, aproximado: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            var path = original.fotoPath
            if (fotoNueva != null) {
                copiarFoto(fotoNueva)?.let { nueva ->
                    original.fotoPath?.let { File(it).delete() }
                    path = nueva
                }
            }
            dao.actualizar(
                original.copy(
                    nombre = nombre.trim(), sexo = sexo, tipo = tipo, fotoPath = path,
                    nacimientoEpochDay = nacimiento?.toEpochDay(), nacimientoAproximado = aproximado
                )
            )
        }
    }

    fun borrarMascota(pet: Pet) {
        viewModelScope.launch(Dispatchers.IO) {
            Recordatorios.cancelarDeMascota(getApplication(), pet.id)
            dao.borrar(pet)
            pet.fotoPath?.let { File(it).delete() }
        }
    }

    fun guardarRegistro(petId: Long, tipo: TipoRegistro, fecha: LocalDate, descripcion: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = dao.insertarRegistro(
                Registro(
                    petId = petId, tipo = tipo, fechaEpochDay = fecha.toEpochDay(),
                    descripcion = descripcion?.trim()?.ifBlank { null }
                )
            )
            if (tipo == TipoRegistro.PIPETA) {
                // Solo la pipeta más reciente genera aviso: así las fechas viejas no llenan de notificaciones
                val ultima = dao.ultimaFecha(petId, tipo) ?: fecha.toEpochDay()
                if (fecha.toEpochDay() >= ultima) {
                    Recordatorios.cancelarDeMascota(getApplication(), petId)
                    Recordatorios.programarPipeta(getApplication(), petId, id, fecha)
                }
            }
        }
    }

    fun borrarRegistro(registro: Registro) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.borrarRegistro(registro)
            Recordatorios.cancelar(getApplication(), registro.id)
        }
    }

    private fun copiarFoto(uri: Uri): String? = runCatching {
        val ctx = getApplication<Application>()
        val archivo = File(ctx.filesDir, "pet_${System.currentTimeMillis()}.jpg")
        ctx.contentResolver.openInputStream(uri)!!.use { entrada ->
            archivo.outputStream().use { salida -> entrada.copyTo(salida) }
        }
        archivo.absolutePath
    }.getOrNull()
}