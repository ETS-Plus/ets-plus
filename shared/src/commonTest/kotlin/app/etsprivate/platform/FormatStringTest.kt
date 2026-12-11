package app.etsprivate.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class FormatStringTest {
    @Test
    fun like_android() {
        assertEquals("3 messages", formatString("%d messages", 3))
        assertEquals("b a", formatString("%2\$s %1\$s", "a", "b"))
        assertEquals("9:05", formatString("%1\$d:%2\$02d", 9, 5))
        assertEquals("50%", formatString("%d%%", 50))
        assertEquals("x y", formatString("%s %s", "x", "y"))
    }
}
