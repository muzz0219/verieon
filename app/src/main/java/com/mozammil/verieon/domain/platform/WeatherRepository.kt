package com.mozammil.verieon.domain.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real current weather for the player's weather overlay
 * (fix/features-platform, 1 Dec 2026 — Echo §1.6 "Weather cover
 * overlay" parity, own code, REA method: Echo's technique was
 * IP-location + a weather repository; the code below is ours).
 *
 * - Location is APPROXIMATE and IP-based only
 *   (https://ipapi.co/json/ — free, no key, no GPS permission, no
 *   fine location). The user never grants location access.
 * - Weather comes from Open-Meteo (https://api.open-meteo.com —
 *   free, NO API key needed). If the user enters their own
 *   OpenWeatherMap key in Settings, that provider is used instead
 *   — the key is stored in DataStore only and sent only to
 *   api.openweathermap.org. No key is ever hardcoded or faked.
 * - Honest states: [WeatherState.Unavailable] whenever the network
 *   is down, the location lookup fails, or either API errors. The
 *   player shows NO weather pill in that state — never a made-up
 *   temperature. The Settings row shows the reason.
 */
data class WeatherData(
    /** Degrees Celsius, as reported by the provider. */
    val temperatureCelsius: Double,
    /** Plain-English condition, e.g. "Clear sky". */
    val condition: String,
    /** WMO weather code (Open-Meteo) or OpenWeatherMap condition id. */
    val conditionCode: Int,
    /** City from the IP lookup, e.g. "Kolkata". Blank when unknown. */
    val city: String,
    /** Which provider served this reading. */
    val provider: String,
    /** Epoch ms the reading was fetched. */
    val fetchedAtMs: Long,
)

sealed interface WeatherState {
    /** Nothing fetched yet (overlay just enabled). */
    data object Idle : WeatherState

    /** A fetch is in flight. */
    data object Loading : WeatherState

    /** Real data — show the pill. */
    data class Available(val data: WeatherData) : WeatherState

    /** No real data — show nothing in the player. */
    data class Unavailable(val reason: String) : WeatherState
}

/** Approximate location from the IP lookup (city + lat/lon). */
data class IpLocation(
    val city: String,
    val latitude: Double,
    val longitude: Double,
)

/**
 * WMO weather-code → plain-English description (Open-Meteo's
 * documented code table). Pure, unit-tested.
 */
fun wmoDescription(code: Int): String = when (code) {
    0 -> "Clear sky"
    1 -> "Mainly clear"
    2 -> "Partly cloudy"
    3 -> "Overcast"
    45, 48 -> "Foggy"
    51 -> "Light drizzle"
    53 -> "Drizzle"
    55 -> "Dense drizzle"
    56, 57 -> "Freezing drizzle"
    61 -> "Slight rain"
    63 -> "Rain"
    65 -> "Heavy rain"
    66, 67 -> "Freezing rain"
    71 -> "Slight snow"
    73 -> "Snow"
    75 -> "Heavy snow"
    77 -> "Snow grains"
    80 -> "Slight rain showers"
    81 -> "Rain showers"
    82 -> "Violent rain showers"
    85, 86 -> "Snow showers"
    95 -> "Thunderstorm"
    96, 99 -> "Thunderstorm with hail"
    else -> "Unknown conditions"
}

/** WMO code → day/night-neutral icon kind, for the pill icon. */
enum class WeatherIconKind { SUNNY, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM }

fun wmoIconKind(code: Int): WeatherIconKind = when (code) {
    0 -> WeatherIconKind.SUNNY
    1, 2 -> WeatherIconKind.PARTLY_CLOUDY
    3 -> WeatherIconKind.CLOUDY
    45, 48 -> WeatherIconKind.FOG
    51, 53, 55, 56, 57 -> WeatherIconKind.DRIZZLE
    61, 63, 65, 66, 67, 80, 81, 82 -> WeatherIconKind.RAIN
    71, 73, 75, 77, 85, 86 -> WeatherIconKind.SNOW
    95, 96, 99 -> WeatherIconKind.STORM
    else -> WeatherIconKind.CLOUDY
}

/** OpenWeatherMap condition id → icon kind (id/100 groups). */
fun openWeatherIconKind(conditionId: Int): WeatherIconKind = when (conditionId / 100) {
    2 -> WeatherIconKind.STORM
    3 -> WeatherIconKind.DRIZZLE
    5 -> WeatherIconKind.RAIN
    6 -> WeatherIconKind.SNOW
    7 -> WeatherIconKind.FOG
    8 -> if (conditionId == 800) WeatherIconKind.SUNNY
        else if (conditionId == 801) WeatherIconKind.PARTLY_CLOUDY
        else WeatherIconKind.CLOUDY
    else -> WeatherIconKind.CLOUDY
}

/**
 * Parse the ipapi.co/json/ body. Returns null when the body has no
 * usable coordinates (the lookup is approximate — a missing city is
 * tolerated, missing coordinates are not). Pure, unit-tested.
 */
fun parseIpLocation(json: String): IpLocation? {
    return try {
        val root = JSONObject(json)
        val latitude = root.optDouble("latitude", Double.NaN)
        val longitude = root.optDouble("longitude", Double.NaN)
        if (latitude.isNaN() || longitude.isNaN()) return null
        IpLocation(
            city = root.optString("city", ""),
            latitude = latitude,
            longitude = longitude,
        )
    } catch (_: Exception) {
        null
    }
}

/**
 * Parse Open-Meteo's `current=temperature_2m,weather_code` body.
 * Returns null when the current block or either field is missing.
 * Pure, unit-tested.
 */
fun parseOpenMeteo(json: String, city: String, fetchedAtMs: Long): WeatherData? {
    return try {
        val current = JSONObject(json).optJSONObject("current") ?: return null
        if (!current.has("temperature_2m") || !current.has("weather_code")) {
            return null
        }
        val code = current.getInt("weather_code")
        WeatherData(
            temperatureCelsius = current.getDouble("temperature_2m"),
            condition = wmoDescription(code),
            conditionCode = code,
            city = city,
            provider = "Open-Meteo",
            fetchedAtMs = fetchedAtMs,
        )
    } catch (_: Exception) {
        null
    }
}

/**
 * Parse OpenWeatherMap's `/data/2.5/weather` body (metric units).
 * Returns null when temp or the weather array is missing. Pure,
 * unit-tested.
 */
fun parseOpenWeatherMap(json: String, city: String, fetchedAtMs: Long): WeatherData? {
    return try {
        val root = JSONObject(json)
        val main = root.optJSONObject("main") ?: return null
        if (!main.has("temp")) return null
        val weather = root.optJSONArray("weather")?.optJSONObject(0) ?: return null
        val conditionId = weather.optInt("id", -1)
        WeatherData(
            temperatureCelsius = main.getDouble("temp"),
            condition = weather.optString("description", "")
                .replaceFirstChar { it.uppercaseChar() }
                .ifBlank { wmoDescription(3) },
            conditionCode = conditionId,
            city = city,
            provider = "OpenWeatherMap",
            fetchedAtMs = fetchedAtMs,
        )
    } catch (_: Exception) {
        null
    }
}

@Singleton
class WeatherRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
) {
    /**
     * One full refresh: IP location → weather provider. Returns the
     * real reading, or null when anything in the chain fails (the
     * caller maps null to [WeatherState.Unavailable] with the
     * reason). Never throws — every failure is a null, never a
     * crash on a background fetch.
     */
    suspend fun fetchCurrent(
        openWeatherMapApiKey: String,
        nowMs: Long = System.currentTimeMillis(),
    ): WeatherData? = withContext(Dispatchers.IO) {
        try {
            val location = fetchIpLocation() ?: return@withContext null
            if (openWeatherMapApiKey.isNotBlank()) {
                fetchOpenWeatherMap(location, openWeatherMapApiKey, nowMs)
            } else {
                fetchOpenMeteo(location, nowMs)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchIpLocation(): IpLocation? {
        val request = Request.Builder()
            .url("https://ipapi.co/json/")
            .header("Accept", "application/json")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return parseIpLocation(body)
        }
    }

    private fun fetchOpenMeteo(location: IpLocation, nowMs: Long): WeatherData? {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=${location.latitude}&longitude=${location.longitude}" +
            "&current=temperature_2m,weather_code&timezone=auto"
        val request = Request.Builder().url(url)
            .header("Accept", "application/json")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return parseOpenMeteo(body, location.city, nowMs)
        }
    }

    private fun fetchOpenWeatherMap(
        location: IpLocation,
        apiKey: String,
        nowMs: Long,
    ): WeatherData? {
        val url = "https://api.openweathermap.org/data/2.5/weather" +
            "?lat=${location.latitude}&lon=${location.longitude}" +
            "&units=metric&appid=$apiKey"
        val request = Request.Builder().url(url)
            .header("Accept", "application/json")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return parseOpenWeatherMap(body, location.city, nowMs)
        }
    }
}
