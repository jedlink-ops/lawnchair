package app.lawnchair.smartspace.provider

import android.content.Context
import android.graphics.drawable.Icon
import app.lawnchair.smartspace.model.SmartspaceAction
import app.lawnchair.smartspace.model.SmartspaceScores
import app.lawnchair.smartspace.model.SmartspaceTarget
import app.lawnchair.util.Temperature
import com.android.launcher3.R
import cz.foxel.weather.GoogleNow
import cz.foxel.weather.GoogleWeather
import cz.foxel.weather.Weather
import cz.foxel.weather.WeatherNow
import kotlinx.coroutines.flow.combine

/** Karta s datem a počasím. Bez známého počasí zůstane jen datum. */
class WeatherProvider(context: Context) :
    SmartspaceDataSource(context, R.string.smartspace_weather, { foxelWeather }) {

    override val disabledTargets = listOf(dateOnly)

    /** Přednost má Google, vlastní počasí je jen záloha. */
    override val internalTargets = combine(GoogleWeather.get(context).updates, Weather.now) { google, own ->
        google?.let(::official) ?: own?.let(::backup) ?: disabledTargets
    }

    private fun official(weather: GoogleNow) = listOf(
        SmartspaceTarget(
            id = "googleWeather",
            headerAction = SmartspaceAction(
                id = "googleWeatherAction",
                icon = weather.icon?.let { Icon.createWithBitmap(it) },
                title = "",
                subtitle = weather.temperature,
                pendingIntent = weather.open,
                onClick = if (weather.open == null) Runnable { Weather.openForecast(context) } else null,
            ),
            score = SmartspaceScores.SCORE_WEATHER,
            featureType = SmartspaceTarget.FeatureType.FEATURE_WEATHER,
        ),
    )

    private fun backup(weather: WeatherNow): List<SmartspaceTarget> {
        val unit = Temperature.preferredUnit() ?: Temperature.Unit.Celsius
        val degrees = Temperature(weather.celsius, Temperature.Unit.Celsius).inUnit(unit)
        return listOf(
            SmartspaceTarget(
                id = "foxelWeather",
                headerAction = SmartspaceAction(
                    id = "foxelWeatherAction",
                    icon = Icon.createWithResource(context, Weather.icon(weather)),
                    title = "",
                    subtitle = "$degrees${unit.suffix}",
                    contentDescription = Weather.describe(weather),
                    onClick = { Weather.openForecast(context) },
                ),
                score = SmartspaceScores.SCORE_WEATHER,
                featureType = SmartspaceTarget.FeatureType.FEATURE_WEATHER,
            ),
        )
    }

    private companion object {
        val dateOnly = SmartspaceTarget(id = "dummyTarget", featureType = SmartspaceTarget.FeatureType.FEATURE_WEATHER)
    }
}
