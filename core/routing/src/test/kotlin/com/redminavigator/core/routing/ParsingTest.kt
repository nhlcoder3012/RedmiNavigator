package com.redminavigator.core.routing

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.ManeuverType
import com.redminavigator.core.model.PlaceSuggestion
import com.redminavigator.core.model.TravelMode
import com.redminavigator.core.navigation.PolylineCodec
import com.redminavigator.core.routing.valhalla.ValhallaProvider
import com.redminavigator.core.routing.vietmap.VietmapProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Parsing tests based on the response formats in the Vietmap/Valhalla docs (sample data, not real API responses). */
class ParsingTest {

    private val pts = listOf(GeoPoint(10.7769, 106.7009), GeoPoint(10.7769, 106.7100), GeoPoint(10.7850, 106.7100))

    @Test
    fun `parse Vietmap route v4`() {
        val enc = PolylineCodec.encode(pts, 5).replace("\\", "\\\\")
        val body = """
            {"license":"vietmap","code":"OK","paths":[{"distance":1890.5,"weight":1,"time":240000,
             "points_encoded":true,"bbox":[106.7,10.77,106.71,10.79],"points":"$enc",
             "instructions":[
               {"distance":990,"heading":90,"sign":0,"interval":[0,1],"text":"","time":120000,"street_name":"Lê Lợi"},
               {"distance":900,"heading":0,"sign":-2,"interval":[1,2],"text":"Rẽ trái vào Nguyễn Huệ","time":120000,"street_name":"Nguyễn Huệ"},
               {"distance":0,"heading":0,"sign":4,"interval":[2,2],"text":"Đến nơi","time":0,"street_name":""}
             ]}]}
        """.trimIndent()
        val routes = VietmapProvider.parseRoute(body, TravelMode.MOTORBIKE)
        assertEquals(1, routes.size)
        val r = routes.single()
        assertEquals(3, r.geometry.size)
        assertEquals(240.0, r.durationSeconds, 0.01)
        assertEquals(listOf(ManeuverType.DEPART, ManeuverType.LEFT, ManeuverType.ARRIVE), r.maneuvers.map { it.type })
        assertEquals(1, r.maneuvers[1].geometryIndex)
        assertEquals("Nguyễn Huệ", r.maneuvers[1].streetName)
    }

    @Test
    fun `Vietmap ZERO_RESULTS gives a readable error`() {
        val e = assertThrows(RoutingException::class.java) {
            VietmapProvider.parseRoute("""{"code":"ZERO_RESULTS","paths":[]}""", TravelMode.MOTORBIKE)
        }
        assertEquals("Không tìm thấy đường đi phù hợp cho xe máy", e.message)
    }

    @Test
    fun `Vietmap 423 error`() {
        assertThrows(RoutingException::class.java) { VietmapProvider.checkHttp(423, "Key expired") }
    }

    @Test
    fun `parse Vietmap autocomplete and place`() {
        val ac = VietmapProvider.parseAutocomplete(
            """[{"ref_id":"auto:abc","distance":1.2,"address":"Quận 1, TP. Hồ Chí Minh","name":"Chợ Bến Thành","display":"Chợ Bến Thành, Quận 1"},{"name":"x"}]"""
        )
        assertEquals(1, ac.size)
        assertEquals("auto:abc", ac[0].id)
        val place = VietmapProvider.parsePlace(
            """{"display":"Chợ Bến Thành, Q1","name":"Chợ Bến Thành","lat":10.7725,"lng":106.698}""",
            PlaceSuggestion("auto:abc", "Chợ Bến Thành", "Q1"),
        )
        assertEquals(10.7725, place.location.lat, 1e-9)
    }

    @Test
    fun `parse Valhalla with polyline6 and alternates`() {
        val enc = PolylineCodec.encode(pts, 6).replace("\\", "\\\\")
        val trip = """{"legs":[{"shape":"$enc","maneuvers":[
            {"type":1,"instruction":"Đi về hướng đông","begin_shape_index":0,"street_names":["Lê Lợi"]},
            {"type":15,"instruction":"Rẽ trái","begin_shape_index":1,"street_names":["Nguyễn Huệ"]},
            {"type":4,"instruction":"Đến nơi","begin_shape_index":2}]}],
            "summary":{"length":1.89,"time":250.0}}"""
        val routes = ValhallaProvider.parse("""{"trip":$trip,"alternates":[{"trip":$trip}]}""", TravelMode.MOTORBIKE)
        assertEquals(2, routes.size)
        assertEquals(1890.0, routes[0].distanceMeters, 0.1)
        assertEquals(ManeuverType.LEFT, routes[0].maneuvers[1].type)
        assertEquals(10.785, routes[0].geometry.last().lat, 1e-6)
    }
}
