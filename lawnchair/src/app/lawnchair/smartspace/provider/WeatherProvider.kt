package app.lawnchair.smartspace.provider

import android.content.Context
import android.graphics.drawable.Icon
import app.lawnchair.smartspace.model.SmartspaceAction
import app.lawnchair.smartspace.model.SmartspaceScores
import app.lawnchair.smartspace.model.SmartspaceTarget
import app.lawnchair.util.Temperature
import com.android.launcher3.R
import cz.foxel.weather.Weather
import kotlinx.coroutines.flow.map

/** Karta s datem a počasím. Bez známého počasí zůstane jen datum. */
class WeatherProvider(context: Context) :
    SmartspaceDataSource(context, R.string.smartspace_weather, { foxelWeather }) {

    override val disabledTargets = listOf(dateOnly)

    override val internalTargets = Weather.now.map { weather ->
        if (weather == null) return@map disabledTargets
        val unit = Temperature.preferredUnit() ?: Temperature.Unit.Celsius
        val degrees = Temperature(weather.celsius, Temperature.Unit.Celsius).inUnit(unit)
        listOf(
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
