package com.mozammil.verieon.domain.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * fix/features-platform — weather parsing + WMO mapping tests.
 * Pure JVM: the parsers take JSON strings and return data, so a
 * provider change that breaks the shape fails here, never as a
 * blank pill on the phone.
 */
class WeatherRepositoryTest {

    @Test
    fun `wmoDescription covers the common codes`() {
        assertEquals("Clear sky", wmoDescription(0))
        assertEquals("Partly cloudy", wmoDescription(2))
        assertEquals("Overcast", wmoDescription(3))
        assertEquals("Foggy", wmoDescription(45))
        assertEquals("Rain", wmoDescription(63))
        assertEquals("Heavy snow", wmoDescription(75))
        assertEquals("Thunderstorm", wmoDescription(95))
        assertEquals("Unknown conditions", wmoDescription(12345))
    }

    @Test
    fun `wmoIconKind groups codes into kinds`() {
        assertEquals(WeatherIconKind.SUNNY, wmoIconKind(0))
        assertEquals(WeatherIconKind.PARTLY_CLOUDY, wmoIconKind(1))
        assertEquals(WeatherIconKind.RAIN, wmoIconKind(63))
        assertEquals(WeatherIconKind.SNOW, wmoIconKind(73))
        assertEquals(WeatherIconKind.STORM, wmoIconKind(95))
        assertEquals(WeatherIconKind.FOG, wmoIconKind(48))
    }

    @Test
    fun `openWeatherIconKind uses the id hundreds group`() {
        assertEquals(WeatherIconKind.STORM, openWeatherIconKind(211))
        assertEquals(WeatherIconKind.RAIN, openWeatherIconKind(501))
        assertEquals(WeatherIconKind.SNOW, openWeatherIconKind(601))
        assertEquals(WeatherIconKind.SUNNY, openWeatherIconKind(800))
        assertEquals(WeatherIconKind.PARTLY_CLOUDY, openWeatherIconKind(801))
        assertEquals(WeatherIconKind.CLOUDY, openWeatherIconKind(804))
    }

    @Test
    fun `parseIpLocation reads city and coordinates`() {
        val location = parseIpLocation(
            """{"city":"Kolkata","latitude":22.5726,"longitude":88.3639}""",
        )
        assertEquals("Kolkata", location?.city)
        assertEquals(22.5726, location?.latitude ?: 0.0, 0.0001)
        assertEquals(88.3639, location?.longitude ?: 0.0, 0.0001)
    }

    @Test
    fun `parseIpLocation tolerates a missing city but not missing coordinates`() {
        assertEquals("", parseIpLocation("""{"latitude":1.0,"longitude":2.0}""")?.city)
        assertNull(parseIpLocation("""{"city":"Kolkata"}"""))
        assertNull(parseIpLocation("not json"))
    }

    @Test
    fun `parseOpenMeteo reads temperature and weather code`() {
        val data = parseOpenMeteo(
            """{"current":{"temperature_2m":28.4,"weather_code":2}}""",
            "Kolkata",
            1_000L,
        )
        assertEquals(28.4, data?.temperatureCelsius ?: 0.0, 0.001)
        assertEquals("Partly cloudy", data?.condition)
        assertEquals(2, data?.conditionCode)
        assertEquals("Kolkata", data?.city)
        assertEquals("Open-Meteo", data?.provider)
        assertEquals(1_000L, data?.fetchedAtMs)
    }

    @Test
    fun `parseOpenMeteo returns null when the current block is incomplete`() {
        assertNull(parseOpenMeteo("""{"current":{"temperature_2m":28.4}}""", "", 0L))
        assertNull(parseOpenMeteo("""{}""", "", 0L))
        assertNull(parseOpenMeteo("garbage", "", 0L))
    }

    @Test
    fun `parseOpenWeatherMap reads temp and description`() {
        val data = parseOpenWeatherMap(
            """{"main":{"temp":21.5},"weather":[{"id":801,"description":"few clouds"}]}""",
            "Kolkata",
            2_000L,
        )
        assertEquals(21.5, data?.temperatureCelsius ?: 0.0, 0.001)
        assertEquals("Few clouds", data?.condition)
        assertEquals(801, data?.conditionCode)
        assertEquals("OpenWeatherMap", data?.provider)
        assertTrue(data?.city == "Kolkata")
    }

    @Test
    fun `parseOpenWeatherMap returns null when temp or weather is missing`() {
        assertNull(
            parseOpenWeatherMap(
                """{"weather":[{"id":800,"description":"clear sky"}]}""",
                "", 0L,
            ),
        )
        assertNull(parseOpenWeatherMap("""{"main":{"temp":20.0}}""", "", 0L))
    }
}
