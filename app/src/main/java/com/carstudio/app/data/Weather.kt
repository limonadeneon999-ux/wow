package com.carstudio.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

@Serializable
data class HourlyForecast(
    val time: String,
    val temperature: Float,
    val code: Int
) {
    /** Heure locale extraite de l'ISO Open-Meteo : "2026-11-26T17:00" -> "17 h". */
    val label: String
        get() = time.substringAfter('T', "").take(2).toIntOrNull()
            ?.let { "%02d h".format(it) } ?: "--"
}

@Serializable
data class DailyForecast(
    val date: String,
    val max: Float,
    val min: Float,
    val code: Int
) {
    /** "2026-11-27" -> "ven. 27" (locale française, première lettre en minuscule). */
    val label: String
        get() = runCatching {
            val parsed = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.FRANCE)
                .parse(date) ?: return@runCatching date
            java.text.SimpleDateFormat("EEE d", java.util.Locale.FRANCE)
                .format(parsed)
                .replace(".", "")
        }.getOrDefault(date)
}

@Serializable
data class WeatherSnapshot(
    val city: String,
    val temperature: Float,
    val apparent: Float,
    val code: Int,
    val updatedAt: Long,
    val hourly: List<HourlyForecast> = emptyList(),
    val maxToday: Float? = null,
    val minToday: Float? = null,
    val daily: List<DailyForecast> = emptyList()
)

object WeatherCodes {
    fun label(code: Int): String = when (code) {
        0 -> "Ciel dégagé"
        1 -> "Plutôt dégagé"
        2 -> "Peu nuageux"
        3 -> "Couvert"
        45, 48 -> "Brouillard"
        51, 53, 55, 56, 57 -> "Bruine"
        61, 63, 65, 66, 67 -> "Pluie"
        71, 73, 75, 77 -> "Neige"
        80, 81, 82 -> "Averses"
        85, 86 -> "Averses de neige"
        95 -> "Orage"
        96, 99 -> "Orage de grêle"
        else -> "Météo"
    }

    fun short(code: Int): String = when (code) {
        0 -> "Dégagé"
        1, 2 -> "Nuageux"
        3 -> "Couvert"
        45, 48 -> "Brouillard"
        51, 53, 55, 56, 57 -> "Bruine"
        61, 63, 65, 66, 67 -> "Pluie"
        71, 73, 75, 77, 85, 86 -> "Neige"
        80, 81, 82 -> "Averses"
        95, 96, 99 -> "Orage"
        else -> "Météo"
    }

    fun glyph(code: Int): String = when (code) {
        0 -> "☀"
        1, 2 -> "⛅"
        3 -> "☁"
        45, 48 -> "≋"
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> "☂"
        71, 73, 75, 77, 85, 86 -> "❄"
        95, 96, 99 -> "⚡"
        else -> "◌"
    }
}

class WeatherRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("car_studio_weather", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun cached(): WeatherSnapshot? =
        prefs.getString(KEY_CACHE, null)?.let {
            runCatching { json.decodeFromString(WeatherSnapshot.serializer(), it) }.getOrNull()
        }

    fun isStale(snapshot: WeatherSnapshot?, minutes: Int): Boolean =
        snapshot == null ||
            System.currentTimeMillis() - snapshot.updatedAt > TimeUnit.MINUTES.toMillis(minutes.toLong())

    fun lastError(): String? = prefs.getString(KEY_ERROR, null)

    suspend fun refresh(city: String): WeatherSnapshot? = withContext(Dispatchers.IO) {
        runCatching {
            val coords = geocode(city) ?: return@runCatching null
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${coords.first}&longitude=${coords.second}" +
                "&current=temperature_2m,apparent_temperature,weather_code" +
                "&hourly=temperature_2m,weather_code" +
                "&daily=temperature_2m_max,temperature_2m_min,weather_code" +
                "&forecast_days=4&timezone=auto"
            val body = get(url) ?: return@runCatching null
            val root = JSONObject(body)
            val current = root.getJSONObject("current")
            val nowHour = current.optString("time").take(13)

            val hourlyJson = root.optJSONObject("hourly")
            val hourly = mutableListOf<HourlyForecast>()
            if (hourlyJson != null) {
                val times = hourlyJson.getJSONArray("time")
                val temps = hourlyJson.getJSONArray("temperature_2m")
                val codes = hourlyJson.getJSONArray("weather_code")
                for (i in 0 until times.length()) {
                    val time = times.getString(i)
                    if (time.take(13) >= nowHour) {
                        hourly += HourlyForecast(
                            time = time,
                            temperature = temps.getDouble(i).toFloat(),
                            code = codes.getInt(i)
                        )
                    }
                    if (hourly.size == 6) break
                }
            }

            val daily = root.optJSONObject("daily")
            val maxToday = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.toFloat()
            val minToday = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.toFloat()

            val days = mutableListOf<DailyForecast>()
            if (daily != null) {
                val dates = daily.optJSONArray("time")
                val maxes = daily.optJSONArray("temperature_2m_max")
                val mins = daily.optJSONArray("temperature_2m_min")
                val codes = daily.optJSONArray("weather_code")
                if (dates != null && maxes != null && mins != null) {
                    for (i in 1 until dates.length()) {
                        days += DailyForecast(
                            date = dates.getString(i),
                            max = maxes.getDouble(i).toFloat(),
                            min = mins.getDouble(i).toFloat(),
                            code = codes?.optInt(i) ?: 0
                        )
                    }
                }
            }

            val snapshot = WeatherSnapshot(
                city = city,
                temperature = current.getDouble("temperature_2m").toFloat(),
                apparent = current.getDouble("apparent_temperature").toFloat(),
                code = current.getInt("weather_code"),
                updatedAt = System.currentTimeMillis(),
                hourly = hourly,
                maxToday = maxToday?.takeIf { !it.isNaN() },
                minToday = minToday?.takeIf { !it.isNaN() },
                daily = days
            )
            prefs.edit()
                .putString(KEY_CACHE, json.encodeToString(WeatherSnapshot.serializer(), snapshot))
                .remove(KEY_ERROR)
                .apply()
            snapshot
        }.onFailure { error ->
            prefs.edit().putString(KEY_ERROR, error.message ?: "erreur réseau").apply()
        }.getOrNull()
    }

    private fun geocode(city: String): Pair<Double, Double>? {
        val key = "geo_" + city.lowercase()
        prefs.getString(key, null)?.let { cached ->
            val parts = cached.split(",")
            if (parts.size == 2) {
                val lat = parts[0].toDoubleOrNull()
                val lon = parts[1].toDoubleOrNull()
                if (lat != null && lon != null) return lat to lon
            }
        }
        val url = "https://geocoding-api.open-meteo.com/v1/search" +
            "?name=${java.net.URLEncoder.encode(city, "UTF-8")}&count=1&language=fr&format=json"
        val body = get(url) ?: return null
        val results = JSONObject(body).optJSONArray("results") ?: return null
        if (results.length() == 0) return null
        val first = results.getJSONObject(0)
        val lat = first.getDouble("latitude")
        val lon = first.getDouble("longitude")
        prefs.edit().putString(key, "$lat,$lon").apply()
        return lat to lon
    }

    private fun get(url: String): String? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (connection.responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val KEY_CACHE = "cache"
        private const val KEY_ERROR = "error"

        fun isWifi(context: Context): Boolean {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
            return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }
    }
}
