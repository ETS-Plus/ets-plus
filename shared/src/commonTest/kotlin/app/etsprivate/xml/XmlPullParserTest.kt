package app.etsprivate.xml

import kotlin.test.Test
import kotlin.test.assertEquals

class XmlPullParserTest {
    private fun events(xml: String): List<String> {
        val p = XmlPullParser(xml)
        val out = mutableListOf<String>()
        var e = p.eventType
        while (e != XmlPullParser.END_DOCUMENT) {
            when (e) {
                XmlPullParser.START_TAG -> out += "<${p.name}>"
                XmlPullParser.END_TAG -> out += "</${p.name}>"
                XmlPullParser.TEXT -> if (p.text.isNotBlank()) out += p.text
            }
            e = p.next()
        }
        return out
    }

    @Test
    fun soap_like_answer() {
        val xml = """<?xml version="1.0" encoding="utf-8"?>
            <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
              <soap:Body><!-- a comment -->
                <Cours><sigle>LOG121</sigle><titre>Conception &amp; prog. &#233;</titre><note/></Cours>
                <x a="1>2"><![CDATA[<raw>]]> tail</x>
              </soap:Body>
            </soap:Envelope>"""
        assertEquals(
            listOf(
                "<soap:Envelope>", "<soap:Body>", "<Cours>", "<sigle>", "LOG121", "</sigle>",
                "<titre>", "Conception & prog. é", "</titre>", "<note>", "</note>", "</Cours>",
                "<x>", "<raw> tail", "</x>", "</soap:Body>", "</soap:Envelope>",
            ),
            events(xml),
        )
    }
}
