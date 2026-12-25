package com.redminavigator.core.navigation

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.Maneuver
import com.redminavigator.core.model.ManeuverType
import org.junit.Assert.assertEquals
import org.junit.Test

class UtilTest {

    @Test
    fun `decode the polyline from Google's documentation`() {
        val pts = PolylineCodec.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, pts.size)
        assertEquals(38.5, pts[0].lat, 1e-6); assertEquals(-120.2, pts[0].lon, 1e-6)
        assertEquals(40.7, pts[1].lat, 1e-6); assertEquals(-120.95, pts[1].lon, 1e-6)
        assertEquals(43.252, pts[2].lat, 1e-6); assertEquals(-126.453, pts[2].lon, 1e-6)
    }

    @Test
    fun `encode then decode round trip with precision 6`() {
        val pts = listOf(GeoPoint(10.776912, 106.700923), GeoPoint(10.780001, 106.69), GeoPoint(21.0285, 105.8542))
        val back = PolylineCodec.decode(PolylineCodec.encode(pts, 6), 6)
        pts.zip(back).forEach { (a, b) -> assertEquals(a.lat, b.lat, 1e-6); assertEquals(a.lon, b.lon, 1e-6) }
    }

    @Test
    fun `Vietnamese distance formatting`() {
        assertEquals("50 m", ViText.distance(48.0))
        assertEquals("200 m", ViText.distance(212.0))
        assertEquals("1,2 km", ViText.distance(1234.0))
        assertEquals("15 km", ViText.distance(15_200.0))
    }

    @Test
    fun `Vietnamese alert texts`() {
        val right = Maneuver(ManeuverType.RIGHT, 0, "Lê Lợi")
        assertEquals("Rẽ phải sau 200 m vào Lê Lợi", ViText.alert(right, AlertBand.M200, 198.0))
        assertEquals("Rẽ phải vào Lê Lợi", ViText.alert(right, AlertBand.NOW, 5.0))
        assertEquals("Quay đầu sau 50 m", ViText.alert(Maneuver(ManeuverType.UTURN_LEFT, 0), AlertBand.M50, 52.0))
        assertEquals("1 giờ 5 phút", ViText.duration(3900.0))
    }

    @Test
    fun `angle difference wraps around`() {
        assertEquals(20.0, Geo.angleDiff(350.0, 10.0), 1e-9)
        assertEquals(180.0, Geo.angleDiff(90.0, 270.0), 1e-9)
    }
}
