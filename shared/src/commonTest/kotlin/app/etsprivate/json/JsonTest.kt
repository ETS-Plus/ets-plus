package app.etsprivate.json

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JsonTest {
    @Test
    fun round_trip_keeps_order_types_and_nesting() {
        val o = JSONObject().put("name", "LOG121").put("credits", 4).put("avg", 81.5).put("done", true)
            .put("tags", JSONArray().put("a").put(JSONObject().put("x", 1)))
        val back = JSONObject(o.toString())
        assertEquals("""{"name":"LOG121","credits":4,"avg":81.5,"done":true,"tags":["a",{"x":1}]}""", o.toString())
        assertEquals("LOG121", back.getString("name"))
        assertEquals(4, back.getInt("credits"))
        assertEquals(81.5, back.getDouble("avg"))
        assertTrue(back.getBoolean("done"))
        assertEquals(1, back.getJSONArray("tags").getJSONObject(1).getInt("x"))
    }

    @Test
    fun reads_like_android_org_json() {
        val o = JSONObject("""{"s":"7","n":7,"d":2.0,"nul":null,"b":"true"}""")
        assertEquals(7, o.getInt("s"))
        assertEquals("7", o.getString("n"))
        assertEquals("2", o.getString("d"))
        assertEquals("null", o.optString("nul"))
        assertTrue(o.isNull("nul"))
        assertEquals("", o.optString("missing"))
        assertEquals("x", o.optString("missing", "x"))
        assertTrue(o.getBoolean("b"))
        assertNull(o.optJSONObject("s"))
        assertFailsWith<JSONException> { o.getString("missing") }
    }

    @Test
    fun put_null_removes_and_keys_iterate_in_order() {
        val o = JSONObject().put("a", 1).put("b", 2).put("a", null)
        assertFalse(o.has("a"))
        assertEquals(listOf("b"), o.keys().asSequence().toList())
        assertEquals(1, o.length())
    }

    @Test
    fun arrays() {
        val a = JSONArray("""[1,"two",{"k":"v"},null]""")
        assertEquals(4, a.length())
        assertEquals(1, a.getInt(0))
        assertEquals("two", a.getString(1))
        assertEquals("v", a.getJSONObject(2).getString("k"))
        assertTrue(a.isNull(3))
        assertFailsWith<JSONException> { JSONArray("{}") }
    }
}

class JsonExtrasTest {
    @Test
    fun put_opt_tokener_and_pretty() {
        val o = JSONObject().putOpt("a", null).putOpt("b", 1)
        assertEquals("""{"b":1}""", o.toString())
        assertEquals("hi", JSONTokener("\"hi\"").nextValue())
        assertEquals("{\n  \"b\": 1\n}", o.toString(2))
    }
}
