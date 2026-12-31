package com.nothinglauncher.core.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Shared lenient `kotlinx.serialization` JSON instance (ignores unknown future keys safely). */
val NtJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = false
    encodeDefaults = false
    coerceInputValues = true
}

@Serializable
data class CachedWeatherDto(
    val city: String = "LOCAL",
    val temp: Int,
    val condition: String = "",
    val high: Int = 0,
    val low: Int = 0,
    val day: Boolean = true,
    val at: Long = 0L,
    val wind: Int = 0,
    val feelsLike: Int? = null,
    val humidity: Int? = null,
    val uv: Double? = null,
    val hTemps: List<Int> = emptyList(),
    val hRain: List<Int> = emptyList(),
)

@Serializable
data class OpenMeteoResponseDto(
    val current: OpenMeteoCurrentDto? = null,
    val daily: OpenMeteoDailyDto? = null,
    val hourly: OpenMeteoHourlyDto? = null,
)

@Serializable
data class OpenMeteoCurrentDto(
    val time: String? = null,
    @SerialName("temperature_2m") val temperature2m: Double? = null,
    @SerialName("apparent_temperature") val apparentTemperature: Double? = null,
    @SerialName("relative_humidity_2m") val relativeHumidity2m: Int? = null,
    @SerialName("uv_index") val uvIndex: Double? = null,
    @SerialName("weather_code") val weatherCode: Int = -1,
    @SerialName("is_day") val isDay: Int = 1,
    @SerialName("wind_speed_10m") val windSpeed10m: Double? = null,
)

@Serializable
data class OpenMeteoDailyDto(
    @SerialName("temperature_2m_max") val maxTemps: List<Double?> = emptyList(),
    @SerialName("temperature_2m_min") val minTemps: List<Double?> = emptyList(),
)

@Serializable
data class OpenMeteoHourlyDto(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m") val temperatures: List<Double?> = emptyList(),
    @SerialName("precipitation_probability") val rainProbs: List<Int?> = emptyList(),
)

@Serializable
data class GeocodingResponseDto(
    val results: List<GeocodingResultDto> = emptyList()
)

@Serializable
data class GeocodingResultDto(
    val latitude: Double? = null,
    val longitude: Double? = null,
)

@Serializable
data class IpLocationResponseDto(
    val success: Boolean = true,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val city: String? = null,
    val region: String? = null,
)

@Serializable
data class BackupEnvelopeHeaderDto(
    val version: Int = 0,
    val hasEncryptedVault: Boolean = false,
    val encryptedVault: kotlinx.serialization.json.JsonElement? = null,
    val hiddenPackages: List<String> = emptyList(),
)
