package com.kanishk.skye

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.*

data class Loc(val name: String, val lat: Double, val lon: Double, val gps: Boolean = false) {
    val key: String get() = "%.2f,%.2f".format(java.util.Locale.US, lat, lon)
}
data class Hour(val time: LocalDateTime, val temp: Double, val code: Int, val pop: Int, val isDay: Boolean)
data class Day(val date: LocalDate, val code: Int, val max: Double, val min: Double, val uv: Double, val pop: Int, val sunrise: LocalDateTime, val sunset: LocalDateTime)
data class Weather(
    val name: String, val temp: Double, val feels: Double, val humidity: Int, val isDay: Boolean, val code: Int,
    val windKmh: Double, val windDeg: Int, val pressure: Double, val visM: Double, val dew: Double,
    val now: LocalDateTime, val hourly: List<Hour>, val daily: List<Day>,
    val aqi: Int?, val pm25: Double?, val pm10: Double?, val fetchedAt: Long
)

enum class Kind { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM }

val RULES = listOf(
    "uv" to "Sunscreen (high UV)", "rain" to "Umbrella (rain chance)", "cold" to "Jacket (cold start)",
    "heat" to "Heat & hydration", "aqi" to "Mask (poor air quality)", "wind" to "Wind & low visibility", "swing" to "Layers (big temp swing)"
)

fun kindOf(c: Int): Kind = when (c) {
    0, 1 -> Kind.CLEAR; 2 -> Kind.PARTLY; 3 -> Kind.CLOUDY; 45, 48 -> Kind.FOG
    51, 53, 55, 56, 57 -> Kind.DRIZZLE; 61, 63, 65, 66, 67, 80, 81, 82 -> Kind.RAIN
    71, 73, 75, 77, 85, 86 -> Kind.SNOW; 95, 96, 99 -> Kind.STORM; else -> Kind.CLOUDY
}
fun labelOf(c: Int): String = when (c) {
    0 -> "Clear sky"; 1 -> "Mainly clear"; 2 -> "Partly cloudy"; 3 -> "Overcast"; 45, 48 -> "Foggy"
    51, 53, 55 -> "Drizzle"; 56, 57 -> "Freezing drizzle"; 61 -> "Light rain"; 63 -> "Rain"; 65 -> "Heavy rain"
    66, 67 -> "Freezing rain"; 71 -> "Light snow"; 73 -> "Snow"; 75, 77 -> "Heavy snow"; 80 -> "Light showers"
    81 -> "Showers"; 82 -> "Violent showers"; 85, 86 -> "Snow showers"; 95 -> "Thunderstorm"; 96, 99 -> "Thunderstorm, hail"
    else -> "Cloudy"
}
fun emojiOf(c: Int, day: Boolean): String = when (kindOf(c)) {
    Kind.CLEAR -> if (day) "☀️" else "🌙"
    Kind.PARTLY -> if (day) "⛅" else "☁️"
    Kind.CLOUDY -> "☁️"; Kind.FOG -> "🌫️"; Kind.DRIZZLE -> "🌦️"; Kind.RAIN -> "🌧️"; Kind.SNOW -> "❄️"; Kind.STORM -> "⛈️"
}

fun deg(c: Double, imp: Boolean) = "${(if (imp) c * 9 / 5 + 32 else c).roundToInt()}°"
fun tmp(c: Double, imp: Boolean) = deg(c, imp) + if (imp) "F" else "C"
fun speed(kmh: Double, imp: Boolean) = if (imp) "${(kmh * 0.621371).roundToInt()} mph" else "${kmh.roundToInt()} km/h"
fun aqiLabel(a: Int) = when { a <= 50 -> "Good"; a <= 100 -> "Moderate"; a <= 150 -> "Unhealthy for sensitive"; a <= 200 -> "Unhealthy"; a <= 300 -> "Very unhealthy"; else -> "Hazardous" }
fun uvLabel(u: Double) = when { u < 3 -> "Low"; u < 6 -> "Moderate"; u < 8 -> "High"; u < 11 -> "Very high"; else -> "Extreme" }
fun compass(d: Int) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[((d + 22) / 45) % 8]

fun moonPhase(d: LocalDate): Double { val jd = d.toEpochDay() + 2440587.5 + 0.5; val p = (jd - 2451550.1) / 29.530588853; return p - floor(p) }
fun moonIllum(p: Double) = (1 - cos(2 * PI * p)) / 2
fun moonName(p: Double) = when {
    p < 0.03 || p > 0.97 -> "New moon"; p < 0.22 -> "Waxing crescent"; p < 0.28 -> "First quarter"; p < 0.47 -> "Waxing gibbous"
    p < 0.53 -> "Full moon"; p < 0.72 -> "Waning gibbous"; p < 0.78 -> "Last quarter"; else -> "Waning crescent"
}
fun daysTo(p: Double, target: Double) = (((target - p + 1.0) % 1.0) * 29.53).roundToInt()

object Api {
    private fun get(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 10000
        try { return c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }
    fun fetch(lat: Double, lon: Double): String {
        val f = get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m,visibility,dew_point_2m" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max&forecast_days=10&timezone=auto")
        val a = try { get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon&current=us_aqi,pm2_5,pm10&timezone=auto") } catch (e: Exception) { "" }
        return JSONObject().put("f", f).put("a", a).put("t", System.currentTimeMillis()).toString()
    }
    fun search(q: String): List<Loc> {
        val r = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(q, "UTF-8")}&count=8&language=en&format=json"))
        val arr = r.optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val label = listOf(o.optString("name"), o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.distinct().joinToString(", ")
            Loc(label, o.getDouble("latitude"), o.getDouble("longitude"))
        }
    }
}

fun parseWeather(name: String, raw: String): Weather {
    val root = JSONObject(raw)
    val f = JSONObject(root.getString("f"))
    val c = f.getJSONObject("current")
    val now = LocalDateTime.parse(c.getString("time"))
    val h = f.getJSONObject("hourly"); val ht = h.getJSONArray("time")
    val hs = (0 until ht.length()).map { i ->
        Hour(LocalDateTime.parse(ht.getString(i)), h.getJSONArray("temperature_2m").optDouble(i, 0.0), h.getJSONArray("weather_code").optInt(i),
            h.getJSONArray("precipitation_probability").optInt(i), h.getJSONArray("is_day").optInt(i) == 1)
    }
    val from = now.truncatedTo(ChronoUnit.HOURS)
    val hourly = hs.filter { !it.time.isBefore(from) }.take(24)
    val d = f.getJSONObject("daily"); val dt = d.getJSONArray("time")
    val daily = (0 until dt.length()).map { i ->
        Day(LocalDate.parse(dt.getString(i)), d.getJSONArray("weather_code").optInt(i), d.getJSONArray("temperature_2m_max").optDouble(i, 0.0),
            d.getJSONArray("temperature_2m_min").optDouble(i, 0.0), d.getJSONArray("uv_index_max").optDouble(i, 0.0),
            d.getJSONArray("precipitation_probability_max").optInt(i), LocalDateTime.parse(d.getJSONArray("sunrise").getString(i)),
            LocalDateTime.parse(d.getJSONArray("sunset").getString(i)))
    }
    var aqi: Int? = null; var p25: Double? = null; var p10: Double? = null
    val a = root.optString("a")
    if (a.isNotBlank()) try {
        val ac = JSONObject(a).getJSONObject("current")
        val v = ac.optInt("us_aqi", -1); if (v >= 0) aqi = v
        val x = ac.optDouble("pm2_5", -1.0); if (x >= 0) p25 = x
        val y = ac.optDouble("pm10", -1.0); if (y >= 0) p10 = y
    } catch (_: Exception) {}
    return Weather(name, c.optDouble("temperature_2m", 0.0), c.optDouble("apparent_temperature", 0.0), c.optInt("relative_humidity_2m"),
        c.optInt("is_day") == 1, c.optInt("weather_code"), c.optDouble("wind_speed_10m", 0.0), c.optInt("wind_direction_10m"),
        c.optDouble("pressure_msl", 1013.0), c.optDouble("visibility", 10000.0), c.optDouble("dew_point_2m", 0.0),
        now, hourly, daily, aqi, p25, p10, root.optLong("t"))
}

fun tipsFor(w: Weather, imp: Boolean, rules: Set<String>): List<String> {
    val d = w.daily.firstOrNull() ?: return emptyList()
    val t = mutableListOf<String>()
    if ("uv" in rules && d.uv >= 5) t += "☀️ UV index ${d.uv.roundToInt()} today — apply sunscreen."
    if ("rain" in rules && d.pop >= 40) t += "☂️ ${d.pop}% chance of rain — carry an umbrella."
    if ("cold" in rules && d.min < 10) t += "🧥 Starts at ${tmp(d.min, imp)} — take a jacket."
    if ("heat" in rules && d.max >= 36) t += "🥵 Up to ${tmp(d.max, imp)} — stay hydrated, avoid the noon sun."
    if ("aqi" in rules && (w.aqi ?: 0) > 150) t += "😷 AQI ${w.aqi} — wear a mask outside."
    if ("wind" in rules && w.windKmh >= 40) t += "💨 Windy (${speed(w.windKmh, imp)}) — hold on to your hat."
    if ("wind" in rules && w.visM < 1000) t += "🌫️ Low visibility — drive carefully."
    if ("swing" in rules && d.max - d.min >= 12) t += "🧣 ${tmp(d.min, imp)} to ${tmp(d.max, imp)} today — carry a layer."
    return t
}
fun rainSoon(w: Weather): String? = w.hourly.take(12).firstOrNull { it.pop >= 50 }
    ?.let { "🌧️ Rain likely around ${it.time.format(java.time.format.DateTimeFormatter.ofPattern("h a"))}." }
