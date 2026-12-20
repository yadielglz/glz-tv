package com.glztv.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationLookupTest {

    @Test
    fun parsesZipCodesAndFlagsPuertoRico() {
        assertEquals(LocationLookup.Query("33844", "", "US", ""), LocationLookup.parse("33844"))
        assertEquals(LocationLookup.Query("00901", "", "PR", ""), LocationLookup.parse("00901"))
        assertEquals(LocationLookup.Query("33844", "Haines City", "US", "Florida"), LocationLookup.parse("Haines City, FL 33844"))
        assertEquals("33844", LocationLookup.parse("33844-1234").zip)
        assertTrue(LocationLookup.isPuertoRicoZip("00725"))
        assertFalse(LocationLookup.isPuertoRicoZip("00802"))
    }

    @Test
    fun turnsPuertoRicoAndStateSuffixesIntoFilters() {
        assertEquals(LocationLookup.Query("", "San Juan", "PR", ""), LocationLookup.parse("San Juan, PR"))
        assertEquals(LocationLookup.Query("", "Ponce", "PR", ""), LocationLookup.parse("Ponce, Puerto Rico"))
        assertEquals(LocationLookup.Query("", "Orlando", "US", "Florida"), LocationLookup.parse("Orlando, FL"))
        assertEquals(LocationLookup.Query("", "Haines City", "", ""), LocationLookup.parse("Haines City"))
    }

    @Test
    fun prZipAsksOpenMeteoWithPuertoRicoFirst() {
        val calls = mutableListOf<String>()
        val place = LocationLookup.resolve("00901") { url ->
            calls += url
            if (url.contains("name=00901") && url.contains("countryCode=PR"))
                """{"results":[{"name":"San Juan","latitude":18.46,"longitude":-66.1,"admin1":"Puerto Rico","country_code":"PR"}]}"""
            else null
        }
        assertNotNull(place)
        assertEquals("PR", place!!.countryCode)
        assertEquals(1, calls.size)
    }

    @Test
    fun zipFallsBackToZippopotam() {
        val place = LocationLookup.resolve("33844") { url ->
            if (url.contains("zippopotam.us/us/33844"))
                """{"places":[{"place name":"Haines City","latitude":"28.11","longitude":"-81.62","state":"Florida","state abbreviation":"FL"}]}"""
            else null
        }
        assertEquals(LocationLookup.Place("Haines City", 28.11, -81.62, "Florida", "US"), place)
    }

    @Test
    fun stateSuffixPicksTheRightCity() {
        val place = LocationLookup.resolve("Kissimmee, FL") { url ->
            if (url.contains("name=Kissimmee"))
                """{"results":[{"name":"Kissimmee","latitude":1,"longitude":1,"admin1":"Texas"},{"name":"Kissimmee","latitude":28.29,"longitude":-81.41,"admin1":"Florida"}]}"""
            else null
        }
        assertEquals(28.29, place!!.latitude, 0.001)
    }
}
