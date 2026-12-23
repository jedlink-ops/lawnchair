package cz.foxel.weather

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.CancellationSignal
import android.util.Log
import com.android.launcher3.R
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

data class WeatherNow(val celsius: Int, val code: Int, val day: Boolean, val time: Long)

/**
 * Teplota a stav počasí vedle data. Data jsou z veřejné služby Open-Meteo bez účtu a klíče,
 * posílá se jí jen poloha zaokrouhlená zhruba na deset kilometrů.
 */
object Weather {
    private const val TAG = "FoxelPocasi"
    private const val REFRESH = 30 * 60_000L
    private const val EXPIRE = 3 * 3_600_000L
    private const val RETRY = 60_000L
    private const val HOUR = 3_600_000L
    const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var lastTry = 0L
    val now = MutableStateFlow<WeatherNow?>(null)

    fun isAllowed(context: Context) = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Při návratu na plochu. Vlastní počasí se stahuje, jen když ho neukazuje Google. Vrací, jestli se právě na něco ptá. */
    fun onHomeShown(activity: Activity, enabled: Boolean): Boolean {
        if (!enabled) return false
        val saved = prefs(activity)
        when (GoogleWeather.get(activity).state) {
            GoogleWeather.State.WORKING -> return false
            GoogleWeather.State.NOT_LINKED -> {
                if (!saved.getBoolean("asked_google", false)) {
                    saved.edit().putBoolean("asked_google", true).apply()
                    MainScope().launch { GoogleWeather.get(activity).link(activity) }
                    return true
                }
                if (isAllowed(activity)) refresh(activity.applicationContext)
                return false
            }
            GoogleWeather.State.WAITING -> {
                if (isAllowed(activity)) refresh(activity.applicationContext)
                return false
            }
            GoogleWeather.State.MISSING -> Unit
        }
        if (!isAllowed(activity)) {
            // O polohu si řekne jen jednou, potom už jde povolit v nastavení plochy.
            if (!saved.getBoolean("asked", false)) {
                saved.edit().putBoolean("asked", true).apply()
                activity.requestPermissions(arrayOf(PERMISSION), 7301)
                return true
            }
            return false
        }
        refresh(activity.applicationContext)
        return false
    }

    fun refresh(context: Context) {
        scope.launch {
            if (!lock.tryLock()) return@launch
            try {
                val time = System.currentTimeMillis()
                if (now.value == null) now.value = load(context)
                val age = time - (now.value?.time ?: 0)
                if (age in 0 until REFRESH || time - lastTry in 0 until RETRY) return@launch
                if (age !in 0 until EXPIRE) now.value = null
                lastTry = time
                val place = place(context) ?: return@launch Unit.also { Log.i(TAG, "poloha není známá") }
                now.value = download(place.first, place.second).also { save(context, it) }
            } catch (e: Exception) {
                Log.i(TAG, "počasí se nestáhlo: $e")
            } finally {
                lock.unlock()
            }
        }
    }

    private fun download(latitude: Double, longitude: Double): WeatherNow {
        val url = String.format(
            Locale.ROOT,
            "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f&current=temperature_2m,weather_code,is_day",
            latitude, longitude,
        )
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        try {
            val current = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getJSONObject("current")
            return WeatherNow(
                celsius = current.getDouble("temperature_2m").roundToInt(),
                code = current.getInt("weather_code"),
                day = current.optInt("is_day", 1) == 1,
                time = System.currentTimeMillis(),
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Čerstvá poloha, jinak naposledy použitá. */
    private suspend fun place(context: Context): Pair<Double, Double>? {
        val saved = prefs(context)
        locate(context)?.let {
            saved.edit().putString("place", "${it.latitude};${it.longitude}").apply()
            return it.latitude to it.longitude
        }
        val parts = saved.getString("place", null)?.split(';')?.mapNotNull { it.toDoubleOrNull() }
        return if (parts?.size == 2) parts[0] to parts[1] else null
    }

    @SuppressLint("MissingPermission")
    private suspend fun locate(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val last = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < HOUR) return last
        for (provider in providers) {
            val fresh = withTimeoutOrNull(12_000) {
                suspendCancellableCoroutine<Location?> { waiting ->
                    val cancel = CancellationSignal()
                    waiting.invokeOnCancellation { cancel.cancel() }
                    runCatching { manager.getCurrentLocation(provider, cancel, context.mainExecutor) { if (waiting.isActive) waiting.resume(it) } }
                        .onFailure { if (waiting.isActive) waiting.resume(null) }
                }
            }
            if (fresh != null) return fresh
        }
        return last
    }

    private fun prefs(context: Context) = context.getSharedPreferences("foxel_weather", Context.MODE_PRIVATE)

    private fun save(context: Context, weather: WeatherNow) =
        prefs(context).edit().putString("now", weather.run { "$celsius;$code;${if (day) 1 else 0};$time" }).apply()

    private fun load(context: Context): WeatherNow? {
        val parts = prefs(context).getString("now", null)?.split(';')?.mapNotNull { it.toLongOrNull() } ?: return null
        if (parts.size != 4 || System.currentTimeMillis() - parts[3] !in 0 until EXPIRE) return null
        return WeatherNow(parts[0].toInt(), parts[1].toInt(), parts[2] == 1L, parts[3])
    }

    /** Předpověď v aplikaci Google jako na Pixelu, bez ní vyhledávání na webu. */
    fun openForecast(context: Context) {
        val google = "com.google.android.googlequicksearchbox"
        val forecast = Intent().setComponent(ComponentName(google, "com.google.android.apps.search.weather.WeatherExportedActivity"))
        val search = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=po%C4%8Das%C3%AD"))
        for (intent in listOf(forecast, search)) {
            if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }

    /** Kódy počasí podle Světové meteorologické organizace. */
    fun icon(weather: WeatherNow): Int = when (weather.code) {
        0, 1 -> if (weather.day) R.drawable.fx_weather_clear_day else R.drawable.fx_weather_clear_night
        2 -> if (weather.day) R.drawable.fx_weather_partly_day else R.drawable.fx_weather_partly_night
        45, 48 -> R.drawable.fx_weather_fog
        in 51..67, in 80..82 -> R.drawable.fx_weather_rain
        in 71..77, 85, 86 -> R.drawable.fx_weather_snow
        in 95..99 -> R.drawable.fx_weather_storm
        else -> R.drawable.fx_weather_cloudy
    }

    fun describe(weather: WeatherNow): String = when (weather.code) {
        0, 1 -> "Jasno"
        2 -> "Polojasno"
        45, 48 -> "Mlha"
        in 51..67, in 80..82 -> "Déšť"
        in 71..77, 85, 86 -> "Sněžení"
        in 95..99 -> "Bouřka"
        else -> "Zataženo"
    }
}
