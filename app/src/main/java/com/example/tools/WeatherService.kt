package com.example.tools

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class GeoResponse(
    val results: List<GeoPlace>? = null
)

data class GeoPlace(
    val name: String,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double
)

data class WeatherForecastResponse(
    val current: CurrentWeatherData? = null
)

data class CurrentWeatherData(
    @Json(name = "temperature_2m") val temperatureC: Double = 0.0,
    @Json(name = "relative_humidity_2m") val humidityPercent: Int = 0,
    @Json(name = "wind_speed_10m") val windKmh: Double = 0.0,
    @Json(name = "weather_code") val weatherCode: Int = 0
)

data class WeatherReport(
    val locationName: String,
    val temperatureC: Double,
    val humidityPercent: Int,
    val windKmh: Double,
    val conditionLabel: String
)

private interface OpenMeteoGeoApi {
    @GET("v1/search")
    suspend fun searchCity(
        @Query("name") name: String,
        @Query("count") count: Int = 1
    ): GeoResponse
}

private interface OpenMeteoForecastApi {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code"
    ): WeatherForecastResponse
}

class WeatherService {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val moshi by lazy {
        Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    }

    private val geoApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://geocoding-api.open-meteo.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenMeteoGeoApi::class.java)
    }

    private val forecastApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenMeteoForecastApi::class.java)
    }

    suspend fun fetchWeatherForCity(city: String): Result<WeatherReport> {
        val trimmed = city.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Enter a city name."))
        return runCatching {
            val geo = geoApi.searchCity(trimmed)
            val place = geo.results?.firstOrNull()
                ?: throw IllegalStateException("City '$trimmed' not found.")
            val forecast = forecastApi.getForecast(place.latitude, place.longitude)
            val current = forecast.current
                ?: throw IllegalStateException("Weather data unavailable for ${place.name}.")
            val label = listOfNotNull(place.name, place.country).joinToString(", ")
            WeatherReport(
                locationName = label,
                temperatureC = current.temperatureC,
                humidityPercent = current.humidityPercent,
                windKmh = current.windKmh,
                conditionLabel = mapWmoCode(current.weatherCode)
            )
        }
    }

    private fun mapWmoCode(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1, 2, 3 -> "Partly Cloudy"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Rain Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Conditions Code $code"
    }
}
