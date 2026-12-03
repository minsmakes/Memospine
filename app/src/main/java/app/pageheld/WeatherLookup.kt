package app.pageheld

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

internal class WeatherActions(val lookup: () -> Unit, val enable: (Boolean) -> Unit)

@Composable
internal fun weatherActions(session: WritingSession, enabled: Boolean, provider: WeatherProvider = BrightSky): WeatherActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var job by remember(session) { mutableStateOf<Job?>(null) }
    var permissionRevision by remember { mutableLongStateOf(-1L) }
    fun fetch(revision: Long) {
        job?.cancel()
        if (revision != session.weatherRevision || session.locked) return
        val time = session.page.entryMillis()
        val site = session.places.firstOrNull { it.lat != null && it.lon != null }
        job = scope.launch {
            session.weatherStatus = "pending"
            try {
                val point = if (site != null) site.lat!! to site.lon!! else approximateFix(context)
                val observation = point?.let { provider.observation(it.first, it.second, time) }
                if (revision != session.weatherRevision || session.locked) return@launch
                if (observation == null) session.weatherStatus = "missing"
                else {
                    session.update(session.page.copy(weather=observation.condition, temperatureC=observation.celsius,
                        weatherStation=observation.station, weatherObserved=observation.observed, weatherSource=observation.source))
                    session.weatherStatus = "found"
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (revision == session.weatherRevision) session.weatherStatus = "missing" }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (permissionRevision == session.weatherRevision) {
            if (allowed) fetch(permissionRevision) else session.weatherStatus = "permission"
        }
    }
    fun request(interactive: Boolean) {
        if (session.places.any { it.lat != null && it.lon != null }) fetch(session.weatherRevision)
        else if (abs(System.currentTimeMillis() - session.page.entryMillis()) > 3_600_000L)
            session.weatherStatus = "place"
        else if (context.checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED) fetch(session.weatherRevision)
        else if (interactive) {
            permissionRevision = session.weatherRevision
            permission.launch(ACCESS_COARSE_LOCATION)
        } else session.weatherStatus = "permission"
    }
    LaunchedEffect(session) {
        if (enabled && session.newEntry && !session.autoWeatherAttempted &&
            session.page.weather.isBlank() && session.page.weatherSource == null) {
            session.autoWeatherAttempted = true
            request(false)
        }
    }
    return WeatherActions({ request(true) }, { value ->
        session.book.setting("autoWeather", value.toString())
        if (!value) {
            job?.cancel()
            permissionRevision = -1L
            session.weatherStatus = ""
        } else if (session.page.weatherSource == null && session.page.weather.isBlank() && session.newEntry) request(true)
        else if (context.checkSelfPermission(ACCESS_COARSE_LOCATION) != PERMISSION_GRANTED) {
            // Authorize future new entries without replacing the open page.
            permissionRevision = -1L
            permission.launch(ACCESS_COARSE_LOCATION)
        }
    })
}
