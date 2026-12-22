package com.glztv.app.model

import androidx.compose.ui.graphics.Color

data class WeatherInfo(
    val temperature: Int,
    val weatherCode: Int,
    val location: String,
    val forecast: List<ForecastDay> = emptyList(),
    val feelsLike: Int = temperature,
    val humidity: Int = 0,
    val windSpeedMph: Int = 0,
    val windDirection: String = "N",
    val uvIndex: Double = 0.0,
    val pressureHpa: Int = 1013,
    val hourly: List<HourlyForecast> = emptyList(),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val alerts: List<String> = emptyList()
)

data class TrafficIncident(
    val road: String,
    val summary: String,
    /** Local name for the route from GLZ Hub, e.g. SR-423 → "John Young Pkwy"; blank when unknown. */
    val roadName: String = "",
    /** "travel" = a highway travel time (route, minutes, delayMinutes); blank = an incident. */
    val kind: String = "",
    val route: String = "",
    val minutes: Int = 0,
    val delayMinutes: Int = 0,
    /** Incidents: short event ("Stop"), direction ("W"), where ("US 27"), area ("ChampionsGate"), mph. */
    val event: String = "",
    val direction: String = "",
    val at: String = "",
    val toPlace: String = "",
    val area: String = "",
    val mph: Int = 0,
    val severity: String = "MODERATE" // "MAJOR", "MODERATE", "MINOR", "CLEAR"
)

/** A ticker news headline from GLZ Hub (local or national; Spanish for Puerto Rico). */
data class NewsHeadline(
    val title: String,
    val source: String = "",
    val scope: String = "national", // "local" or "national"
    val lang: String = "en"
)

/**
 * A ticker flight from GLZ Hub (bluebird). kind = "overhead" (nearest aircraft, ADS-B) or
 * "departure" / "arrival" (the location's airport board).
 */
data class TickerFlight(
    val kind: String,
    val flight: String,
    val airline: String = "",
    val airlineIata: String = "",
    val airlineLogo: String = "",
    val origin: String = "",
    val originCity: String = "",
    val destination: String = "",
    val destinationCity: String = "",
    val aircraft: String = "",
    val altitudeFt: Int = 0,
    val trend: String = "", // "CLIMBING", "DESCENDING", "LEVEL"
    val distanceMi: Int = 0,
    val bearing: String = "",
    val time: String = "",
    val gate: String = "",
    val status: String = "",
    val airport: String = "",
    val squawk: String = "",
    val emergency: Boolean = false,
    val isPrivate: Boolean = false
)

data class ForecastDay(
    val date: String,
    val weatherCode: Int,
    val high: Int,
    val low: Int,
    val precipitationChance: Int
)

data class HourlyForecast(
    val timeLabel: String,
    val weatherCode: Int,
    val temperature: Int,
    val precipitationChance: Int
)

data class NetworkInfo(val connection: String, val isp: String)

data class EntertainmentApp(
    val name: String,
    val packageName: String,
    val accent: Color
)

