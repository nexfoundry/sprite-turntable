package app.nexfoundry.turntable
import org.junit.Assert.assertEquals
import org.junit.Test

class AngleMapTest {
    @Test fun front() = assertEquals(0, AngleMap.frameAt(0f))
    @Test fun knots() { // source angle = -yaw mod 360
        assertEquals(16, AngleMap.frameAt(-65f)); assertEquals(36, AngleMap.frameAt(180f))
        assertEquals(48, AngleMap.frameAt(-270f)); assertEquals(0, AngleMap.frameAt(-360f))
    }
    @Test fun alwaysInRange() { var y = -720f; while (y < 720f) { val f = AngleMap.frameAt(y); assert(f in 0..71); y += 0.5f } }
}
