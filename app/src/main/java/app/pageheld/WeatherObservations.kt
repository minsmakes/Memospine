package app.pageheld

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.LocationManager
import android.os.CancellationSignal
import android.util.LruCache
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.math.round

internal data class Observation(val condition: String, val celsius: Double?, val station: String?,
    val observed: Long, val source: String)

internal fun interface WeatherProvider {
    suspend fun observation(latitude: Double, longitude: Double, timestamp: Long): Observation?
}

internal object BrightSky : WeatherProvider {
    private val cache = LruCache<String, Observation>(48)
    private const val HOUR = 3_600_000L

    override suspend fun observation(latitude: Double, longitude: Double, timestamp: Long): Observation? =
        withContext(Dispatchers.IO) {
            val hour = Math.floorDiv(timestamp, HOUR) * HOUR
            val lat = round(latitude * 10) / 10
            val lon = round(longitude * 10) / 10
            val key = "$lat,$lon,$hour"
            cache.get(key)?.let { return@withContext it }
            val from = Instant.ofEpochMilli(hour - HOUR)
            val until = Instant.ofEpochMilli(hour)
            val url = URL("https://api.brightsky.dev/weather?lat=$lat&lon=$lon&date=$from&last_date=$until&max_dist=35000")
            val call = url.openConnection() as HttpURLConnection
            try {
                call.connectTimeout = 5000
                call.readTimeout = 5000
                call.setRequestProperty("User-Agent", "Memospine/2.3 (github.com/minsmakes/Pageheld)")
                if (call.responseCode != 200) return@withContext null
                val result = call.inputStream.bufferedReader().use { parse(JSONObject(it.readText()), hour) }
                if (result != null && result.observed == hour) cache.put(key, result)
                result
            } finally { call.disconnect() }
        }

    internal fun parse(json: JSONObject, hour: Long): Observation? {
        val sources = json.getJSONArray("sources")
        val stations = (0 until sources.length()).map { sources.getJSONObject(it) }
            .filter { it.optString("observation_type") in setOf("historical", "current", "synop") &&
                it.optDouble("distance", Double.POSITIVE_INFINITY) <= 35000 }
            .associateBy { it.getInt("id") }
        val rows = json.getJSONArray("weather")
        return (0 until rows.length()).mapNotNull { i ->
            val row = rows.getJSONObject(i)
            val station = stations[row.getInt("source_id")] ?: return@mapNotNull null
            val fallback = row.optJSONObject("fallback_source_ids")
            if (fallback != null && fallback.keys().asSequence().any { fallback.getInt(it) !in stations })
                return@mapNotNull null
            val observed = Instant.parse(row.getString("timestamp")).toEpochMilli()
            if (observed !in (hour - HOUR)..hour) return@mapNotNull null
            val condition = when (row.optString("icon")) {
                "clear-day" -> "Sunny"
                "clear-night" -> "Clear night"
                "partly-cloudy-day" -> "Partly cloudy"
                "partly-cloudy-night" -> "Cloudy night"
                "cloudy" -> "Cloudy"
                "rain", "sleet" -> "Rainy"
                "thunderstorm" -> "Stormy"
                "snow", "hail" -> "Snowy"
                "fog" -> "Foggy"
                "wind" -> "Windy"
                else -> "Unknown"
            }
            val temperature = row.optDouble("temperature").takeIf { it.isFinite() }
            if (condition == "Unknown" && temperature == null) return@mapNotNull null
            Observation(condition, temperature, station.optString("station_name").ifBlank { null },
                observed, "Deutscher Wetterdienst via Bright Sky")
        }.maxByOrNull { it.observed }
    }
}

internal suspend fun approximateFix(context: Context): Pair<Double, Double>? {
    if (context.checkSelfPermission(ACCESS_COARSE_LOCATION) != PERMISSION_GRANTED) return null
    val manager = context.getSystemService(LocationManager::class.java)
    if (!manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return null
    return withTimeoutOrNull(9000) {
        suspendCancellableCoroutine { continuation ->
            val cancel = CancellationSignal()
            continuation.invokeOnCancellation { cancel.cancel() }
            LocationManagerCompat.getCurrentLocation(manager, LocationManager.NETWORK_PROVIDER, cancel,
                context.mainExecutor) { location ->
                if (continuation.isActive) continuation.resume(location?.let { it.latitude to it.longitude })
            }
        }
    }
}
