package app.nexfoundry.turntable
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

class AngleMapTest {
    @Test fun front() = assertEquals(0, AngleMap.frameAt(0f))
    @Test fun knots() { // source angle = -yaw mod 360
        assertEquals(16, AngleMap.frameAt(-65f)); assertEquals(36, AngleMap.frameAt(180f))
        assertEquals(48, AngleMap.frameAt(-270f)); assertEquals(0, AngleMap.frameAt(-360f))
    }
    @Test fun alwaysInRange() { var y = -720f; while (y < 720f) { val f = AngleMap.frameAt(y); assert(f in 0..71); y += 0.5f } }
}

class AngleMapMoreTest {
    @Test fun validateDefaultAndIdentity() {
        assertEquals(null, AngleMap.validate(AngleMap.DEFAULT)); assertEquals(null, AngleMap.validate(AngleMap.IDENTITY))
    }
    @Test fun validateRejects() {
        assert(AngleMap.validate(listOf(0f to 0f, 100f to 30f, 90f to 40f, 360f to 72f)) != null)
        assert(AngleMap.validate(listOf(0f to 0f, 100f to 40f, 200f to 30f, 360f to 72f)) != null)
        assert(AngleMap.validate(listOf(0f to 0f, 300f to 72f)) != null)
    }
    @Test fun encodeDecode() = assertEquals(AngleMap.DEFAULT, AngleMap.decode(AngleMap.encode(AngleMap.DEFAULT)))
    @Test fun decodeGarbage() = assertEquals(null, AngleMap.decode("nope"))
    @Test fun identityMap() { assertEquals(0, AngleMap.frameAt(0f, AngleMap.IDENTITY)); assertEquals(18, AngleMap.frameAt(-90f, AngleMap.IDENTITY)); assertEquals(36, AngleMap.frameAt(180f, AngleMap.IDENTITY)) }
    @Test fun names() = assertEquals("orbit_007.png", frameName(7))
    @Test fun labels() { assertEquals("Front", angleLabel(0f)); assertEquals("Back", angleLabel(180f)); assertEquals("-90°", angleLabel(-90f)); assertEquals("+90°", angleLabel(91f)) }
    @Test fun ring() {
        val g = RingGeom(100f, 100f, 50f, 20f)
        assertEquals(0f, Ring.wrappedFromPoint(100f, 120f, g), 0.01f)
        assertEquals(90f, Ring.wrappedFromPoint(150f, 100f, g), 0.01f)
        assertEquals(-90f, Ring.wrappedFromPoint(50f, 100f, g), 0.01f)
        assert(abs(Ring.wrappedFromPoint(100f, 80f, g)) > 179.9f)
        val p = Ring.pointFor(-90f, g); assertEquals(50f, p.first, 0.01f)
        assert(Ring.hit(100f, 121f, g, 5f)); assert(!Ring.hit(100f, 100f, g, 5f))
    }
    @Test fun yawForFrame() { for (f in 0..71) assertEquals(f, AngleMap.frameAt(AngleMap.yawForFrame(f, AngleMap.DEFAULT), AngleMap.DEFAULT)) }
}
