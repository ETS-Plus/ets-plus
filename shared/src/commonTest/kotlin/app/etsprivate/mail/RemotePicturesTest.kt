package app.etsprivate.mail

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RemotePicturesTest {
    @Test
    fun theRuleComesBeforeAnythingTheSenderWrote() {
        val rule = "<meta http-equiv=\"Content-Security-Policy\""
        val sneaky = "<img src=https://a.b/1.gif><!-- <head> --><html><head></head><body>hi</body></html>"
        assertTrue(wrapEmailHtml(sneaky, pictures = false).startsWith(rule))
        assertTrue(wrapEmailHtml("<!DOCTYPE html><html><body>hi</body></html>", pictures = false).startsWith("<!DOCTYPE html>$rule"))
        assertFalse(rule in wrapEmailHtml(sneaky, pictures = true))
    }

    @Test
    fun theButtonShowsOnlyWhenThereIsSomethingToFetch() {
        listOf(
            "<img src=\"https://a.b/1.png\">", "<IMG SRC = 'http://a.b/1.png'>", "<img src=//a.b/1.png>",
            "<td background=\"https://a.b/1.png\">", "<div style=\"background:url('https://a.b/1.png')\">", "<img srcset=\"https://a.b/1.png 2x\">",
        ).forEach { assertTrue(hasRemotePictures(it), it) }
        listOf("<img src=\"cid:logo\">", "<img src=\"data:image/png;base64,AA//\">", "<a href=\"https://a.b/\">a</a>")
            .forEach { assertEquals(false, hasRemotePictures(it), it) }
    }
}
