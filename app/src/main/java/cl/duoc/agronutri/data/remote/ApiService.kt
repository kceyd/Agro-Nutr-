package cl.duoc.agronutri.data.remote

import cl.duoc.agronutri.BuildConfig
import cl.duoc.agronutri.data.local.Medicion
import cl.duoc.agronutri.data.local.Predio
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

// ---------- DTOs (la forma del JSON que viaja a cada microservicio) ----------

data class PredioDto(
    val idLocal: Int,
    val nombre: String,
    val superficieHa: Double
)

data class MedicionDto(
    val idLocal: Int,
    val predioId: Int,
    val cultivo: String,
    val etapa: String,
    val ph: Double,
    val ce: Double,
    val n: Double,
    val p: Double,
    val k: Double,
    val ca: Double,
    val mg: Double,
    val fechaMillis: Long,
    val validada: Boolean
)

data class UsuarioRegistroDto(
    val nombre: String,
    val correo: String,
    val password: String,
    val rol: String
)

// ---------- Contratos con los 3 microservicios Spring Boot (carpeta backend/) ----------

/** predios-service (puerto 8081). Idempotente: reenviar el mismo predio no lo duplica. */
interface PrediosApi {
    @POST("api/predios/sync")
    suspend fun sincronizar(@Body predios: List<PredioDto>): Response<Unit>
}

/** mediciones-service (puerto 8083). Idempotente por idLocal. */
interface MedicionesApi {
    @POST("api/mediciones/sync")
    suspend fun sincronizar(@Body mediciones: List<MedicionDto>): Response<Unit>
}

data class UsuarioLoginDto(
    val correo: String,
    val password: String,
    val rol: String
)

/** Respuesta de usuarios-service (nunca trae la contraseña ni su hash). */
data class UsuarioRemotoDto(
    val id: Long,
    val nombre: String,
    val correo: String,
    val rol: String,
    val activo: Boolean
)

/** usuarios-service (puerto 8082). */
interface UsuariosApi {
    @POST("api/usuarios/registro")
    suspend fun registrar(@Body usuario: UsuarioRegistroDto): Response<Unit>

    /** 200 con el usuario si las credenciales y el perfil son correctos; 401 si no. */
    @POST("api/usuarios/login")
    suspend fun login(@Body credenciales: UsuarioLoginDto): Response<UsuarioRemotoDto>
}

object RetrofitProvider {
    // El host sale de local.properties (backend.host) a través de BuildConfig.
    // Por defecto es 10.0.2.2, el localhost del PC visto desde el emulador de Android Studio.
    private val HOST = "http://${BuildConfig.BACKEND_HOST}"

    // Tiempos cortos: si el PC no responde, la app sigue offline y reintenta después.
    private val cliente = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private fun <T> crear(puerto: Int, servicio: Class<T>): T =
        Retrofit.Builder()
            .baseUrl("$HOST:$puerto/")
            .client(cliente)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(servicio)

    val predios: PrediosApi by lazy { crear(8081, PrediosApi::class.java) }
    val usuarios: UsuariosApi by lazy { crear(8082, UsuariosApi::class.java) }
    val mediciones: MedicionesApi by lazy { crear(8083, MedicionesApi::class.java) }
}

fun Predio.aDto() = PredioDto(idLocal = id, nombre = nombre, superficieHa = superficieHa)

fun Medicion.aDto() = MedicionDto(
    idLocal = id, predioId = predioId, cultivo = cultivo, etapa = etapa,
    ph = ph, ce = ce, n = n, p = p, k = k, ca = ca, mg = mg,
    fechaMillis = fechaMillis, validada = validada
)
