package com.example.mascotas

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.Period

enum class Sexo(val etiqueta: String) { MACHO("Macho"), HEMBRA("Hembra") }
enum class TipoAnimal(val etiqueta: String) { PERRO("Perro"), GATO("Gato"), OTRO("Otro") }
enum class TipoRegistro(val titulo: String) {
    ANTIPARASITARIO("Desparasitación"),
    VISITA_VETERINARIO("Visitas al veterinario"),
    VACUNA_ANTIRRABICA("Registros de vacunas"),
    PIPETA("Colocación de pipetas")
}

@Entity(tableName = "pets")
data class Pet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val sexo: Sexo,
    val tipo: TipoAnimal,
    val fotoPath: String? = null,
    // Fecha de nacimiento (o estimada a partir de la edad aproximada). Null = sin datos de edad.
    val nacimientoEpochDay: Long? = null,
    val nacimientoAproximado: Boolean = false
)

/** Edad calculada a partir de la fecha de nacimiento. Devuelve null si no hay datos. */
fun Pet.edadTexto(hoy: LocalDate = LocalDate.now()): String? {
    val nac = nacimientoEpochDay?.let { LocalDate.ofEpochDay(it) } ?: return null
    if (nac.isAfter(hoy)) return null
    val p = Period.between(nac, hoy)
    val a = p.years
    val m = p.months
    val anios = "$a ${if (a == 1) "año" else "años"}"
    val meses = "$m ${if (m == 1) "mes" else "meses"}"
    val texto = when {
        a == 0 && m == 0 -> "Menos de 1 mes"
        a == 0 -> meses
        m == 0 -> anios
        else -> "$anios y $meses"
    }
    return if (nacimientoAproximado) "Aprox. $texto" else texto
}

@Entity(
    tableName = "registros",
    foreignKeys = [ForeignKey(
        entity = Pet::class, parentColumns = ["id"], childColumns = ["petId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("petId")]
)
data class Registro(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val petId: Long,
    val tipo: TipoRegistro,
    val fechaEpochDay: Long,
    val descripcion: String? = null // motivo de la visita, o nombre de la vacuna
)

@Dao
interface PetDao {
    @Query("SELECT * FROM pets ORDER BY nombre COLLATE NOCASE")
    fun todas(): Flow<List<Pet>>

    @Query("SELECT * FROM pets WHERE id = :id")
    fun mascota(id: Long): Flow<Pet?>

    @Query("SELECT * FROM pets WHERE id = :id")
    suspend fun mascotaUna(id: Long): Pet?

    @Insert
    suspend fun insertar(pet: Pet)

    @Update
    suspend fun actualizar(pet: Pet)

    @Delete
    suspend fun borrar(pet: Pet) // los registros se borran solos (CASCADE)

    @Query("SELECT * FROM registros WHERE id = :id")
    suspend fun registroPorId(id: Long): Registro?

    @Query("SELECT * FROM registros WHERE petId = :petId AND tipo = :tipo ORDER BY fechaEpochDay DESC, id DESC")
    fun registros(petId: Long, tipo: TipoRegistro): Flow<List<Registro>>

    @Insert
    suspend fun insertarRegistro(registro: Registro): Long

    @Query("SELECT MAX(fechaEpochDay) FROM registros WHERE petId = :petId AND tipo = :tipo")
    suspend fun ultimaFecha(petId: Long, tipo: TipoRegistro): Long?

    @Delete
    suspend fun borrarRegistro(registro: Registro)
}

@Database(entities = [Pet::class, Registro::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun petDao(): PetDao

    companion object {
        @Volatile private var instancia: AppDatabase? = null
        fun get(context: Context): AppDatabase = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "mascotas.db"
            ).fallbackToDestructiveMigration() // solo mientras la app está en desarrollo
                .build().also { instancia = it }
        }
    }
}