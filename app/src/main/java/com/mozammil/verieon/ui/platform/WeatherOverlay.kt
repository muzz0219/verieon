package com.mozammil.verieon.ui.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.SevereCold
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.WbCloudy
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.domain.platform.WeatherData
import com.mozammil.verieon.domain.platform.WeatherIconKind
import com.mozammil.verieon.domain.platform.WeatherState
import com.mozammil.verieon.domain.platform.openWeatherIconKind
import com.mozammil.verieon.domain.platform.wmoIconKind
import kotlin.math.roundToInt

/**
 * Weather overlay pill for the player (fix/features-platform).
 *
 * Shows REAL weather only: temperature + condition + city from
 * [WeatherState.Available]. When the state is Loading / Idle /
 * Unavailable, this renders nothing — the player never shows a
 * made-up temperature. The pill floats over the top of the
 * artwork zone (translucent dark, white text) in every skin.
 */
@Composable
fun WeatherOverlayPill(
    state: WeatherState,
    modifier: Modifier = Modifier,
) {
    val data = (state as? WeatherState.Available)?.data ?: return
    Row(
        modifier = modifier
            .background(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = data.iconVector(),
            contentDescription = data.condition,
            tint = Color.White,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "${data.temperatureCelsius.roundToInt()}°C · ${data.condition}",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
        )
        if (data.city.isNotBlank()) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = data.city,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.75f),
            )
        }
    }
}

/** Provider-aware icon kind: Open-Meteo uses WMO codes, OWM uses its own ids. */
private fun WeatherData.iconKind(): WeatherIconKind =
    if (provider == "OpenWeatherMap") openWeatherIconKind(conditionCode)
    else wmoIconKind(conditionCode)

private fun WeatherData.iconVector() = when (iconKind()) {
    WeatherIconKind.SUNNY -> Icons.Filled.WbSunny
    WeatherIconKind.PARTLY_CLOUDY -> Icons.Filled.CloudQueue
    WeatherIconKind.CLOUDY -> Icons.Filled.WbCloudy
    WeatherIconKind.FOG -> Icons.Filled.Cloud
    WeatherIconKind.DRIZZLE -> Icons.Filled.Grain
    WeatherIconKind.RAIN -> Icons.Filled.Grain
    WeatherIconKind.SNOW -> Icons.Filled.SevereCold
    WeatherIconKind.STORM -> Icons.Filled.Thunderstorm
}
