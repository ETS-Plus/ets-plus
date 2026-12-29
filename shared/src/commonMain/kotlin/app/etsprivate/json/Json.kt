package app.etsprivate.json

import kotlin.math.abs
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray as KArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject as KObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

class JSONException(message: String) : RuntimeException(message)

object JSONNull {
    override fun toString() = "null"
}

class JSONObject() {
    private val map = LinkedHashMap<String, Any?>()

    constructor(json: String) : this() {
        val element = try {
            Json.parseToJsonElement(json)
        } catch (e: Exception) {
            throw JSONException("Value is not JSON: ${e.message}")
        }
        val o = element as? KObject ?: throw JSONException("Value is not a JSON object")
        for ((k, v) in o) map[k] = fromElement(v)
    }

    fun putOpt(name: String, value: Any?): JSONObject = if (value == null) this else put(name, value)

    fun put(name: String, value: Any?): JSONObject {
        if (value == null) map.remove(name) else map[name] = wrap(value)
        return this
    }

    fun opt(name: String): Any? = map[name]
    fun has(name: String) = map.containsKey(name)
    fun isNull(name: String) = map[name].let { it == null || it === JSONNull }
    fun remove(name: String): Any? = map.remove(name)
    fun length() = map.size
    fun keys(): Iterator<String> = map.keys.toList().iterator()
    fun names(): JSONArray? = if (map.isEmpty()) null else JSONArray().also { a -> map.keys.forEach { a.put(it) } }

    fun get(name: String): Any = map[name] ?: throw JSONException("No value for $name")

    fun getString(name: String): String = asString(get(name)) ?: throw JSONException("Value at $name is null")
    fun optString(name: String, fallback: String = ""): String = asString(map[name]) ?: fallback

    fun getInt(name: String): Int = asDouble(get(name))?.toInt() ?: throw notA(name, "int")
    fun optInt(name: String, fallback: Int = 0): Int = asDouble(map[name])?.toInt() ?: fallback
    fun getLong(name: String): Long = asLong(get(name)) ?: throw notA(name, "long")
    fun optLong(name: String, fallback: Long = 0L): Long = asLong(map[name]) ?: fallback
    fun getDouble(name: String): Double = asDouble(get(name)) ?: throw notA(name, "double")
    fun optDouble(name: String, fallback: Double = Double.NaN): Double = asDouble(map[name]) ?: fallback
    fun getBoolean(name: String): Boolean = asBoolean(get(name)) ?: throw notA(name, "boolean")
    fun optBoolean(name: String, fallback: Boolean = false): Boolean = asBoolean(map[name]) ?: fallback

    fun getJSONObject(name: String): JSONObject = get(name) as? JSONObject ?: throw notA(name, "JSONObject")
    fun optJSONObject(name: String): JSONObject? = map[name] as? JSONObject
    fun getJSONArray(name: String): JSONArray = get(name) as? JSONArray ?: throw notA(name, "JSONArray")
    fun optJSONArray(name: String): JSONArray? = map[name] as? JSONArray

    private fun notA(name: String, type: String) = JSONException("Value at $name is not a $type")

    fun toElement(): JsonElement = KObject(map.mapValues { toElement(it.value) })
    override fun toString(): String = toElement().toString()
    fun toString(indentSpaces: Int): String = pretty(toElement(), indentSpaces)
}

class JSONArray() {
    private val list = ArrayList<Any?>()

    constructor(json: String) : this() {
        val element = try {
            Json.parseToJsonElement(json)
        } catch (e: Exception) {
            throw JSONException("Value is not JSON: ${e.message}")
        }
        val a = element as? KArray ?: throw JSONException("Value is not a JSON array")
        for (v in a) list.add(fromElement(v))
    }

    constructor(values: Collection<*>) : this() {
        values.forEach { put(it) }
    }

    fun put(value: Any?): JSONArray {
        list.add(if (value == null) JSONNull else wrap(value))
        return this
    }

    fun length() = list.size
    fun opt(index: Int): Any? = list.getOrNull(index)
    fun get(index: Int): Any = list.getOrNull(index) ?: throw JSONException("Index $index out of range [0..${list.size})")
    fun isNull(index: Int) = list.getOrNull(index).let { it == null || it === JSONNull }
    fun remove(index: Int): Any? = if (index in list.indices) list.removeAt(index) else null

    fun getString(index: Int): String = asString(get(index)) ?: throw JSONException("Value at $index is null")
    fun optString(index: Int, fallback: String = ""): String = asString(opt(index)) ?: fallback
    fun getInt(index: Int): Int = asDouble(get(index))?.toInt() ?: throw JSONException("Value at $index is not an int")
    fun optInt(index: Int, fallback: Int = 0): Int = asDouble(opt(index))?.toInt() ?: fallback
    fun getLong(index: Int): Long = asLong(get(index)) ?: throw JSONException("Value at $index is not a long")
    fun optLong(index: Int, fallback: Long = 0L): Long = asLong(opt(index)) ?: fallback
    fun getDouble(index: Int): Double = asDouble(get(index)) ?: throw JSONException("Value at $index is not a double")
    fun optDouble(index: Int, fallback: Double = Double.NaN): Double = asDouble(opt(index)) ?: fallback
    fun getBoolean(index: Int): Boolean = asBoolean(get(index)) ?: throw JSONException("Value at $index is not a boolean")
    fun optBoolean(index: Int, fallback: Boolean = false): Boolean = asBoolean(opt(index)) ?: fallback
    fun getJSONObject(index: Int): JSONObject = get(index) as? JSONObject ?: throw JSONException("Value at $index is not a JSONObject")
    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject
    fun getJSONArray(index: Int): JSONArray = get(index) as? JSONArray ?: throw JSONException("Value at $index is not a JSONArray")
    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray

    fun toElement(): JsonElement = KArray(list.map { toElement(it) })
    override fun toString(): String = toElement().toString()
    fun toString(indentSpaces: Int): String = pretty(toElement(), indentSpaces)
}

class JSONTokener(private val json: String) {
    fun nextValue(): Any = try {
        fromElement(Json.parseToJsonElement(json))
    } catch (e: Exception) {
        throw JSONException("Value is not JSON: ${e.message}")
    }
}

@OptIn(ExperimentalSerializationApi::class)
private fun pretty(e: JsonElement, indent: Int): String =
    Json { prettyPrint = true; prettyPrintIndent = " ".repeat(indent) }.encodeToString(JsonElement.serializer(), e)

private fun wrap(value: Any): Any = when (value) {
    is JSONObject, is JSONArray, is String, is Boolean, JSONNull -> value
    is Int, is Long, is Short, is Byte -> (value as Number).toLong()
    is Float -> value.toDouble()
    is Double -> value
    is Collection<*> -> JSONArray(value)
    is Map<*, *> -> JSONObject().also { o -> value.forEach { (k, v) -> o.put(k.toString(), v) } }
    else -> value.toString()
}

private fun fromElement(e: JsonElement): Any = when (e) {
    is JsonNull -> JSONNull
    is KObject -> JSONObject().also { o -> e.forEach { (k, v) -> o.put(k, fromElement(v)) } }
    is KArray -> JSONArray().also { a -> e.forEach { a.put(fromElement(it)) } }
    is JsonPrimitive -> when {
        e.isString -> e.content
        e.booleanOrNull != null -> e.booleanOrNull!!
        e.content.none { it == '.' || it == 'e' || it == 'E' } && e.longOrNull != null -> e.longOrNull!!
        e.doubleOrNull != null -> e.doubleOrNull!!
        else -> e.content
    }
}

private fun toElement(v: Any?): JsonElement = when (v) {
    null, JSONNull -> JsonNull
    is JSONObject -> v.toElement()
    is JSONArray -> v.toElement()
    is String -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is Long -> JsonPrimitive(v)
    is Double -> if (v.isNaN() || v.isInfinite()) JsonNull else if (v == v.toLong().toDouble() && abs(v) < 1e15) JsonPrimitive(v.toLong()) else JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    else -> JsonPrimitive(v.toString())
}

private fun asString(v: Any?): String? = when (v) {
    null -> null
    is String -> v
    is Double -> if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
    else -> v.toString()
}

private fun asDouble(v: Any?): Double? = when (v) {
    is Number -> v.toDouble()
    is String -> v.trim().toDoubleOrNull()
    else -> null
}

private fun asLong(v: Any?): Long? = when (v) {
    is Long -> v
    is Number -> v.toLong()
    is String -> v.trim().let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
    else -> null
}

private fun asBoolean(v: Any?): Boolean? = when (v) {
    is Boolean -> v
    is String -> when (v.lowercase()) { "true" -> true; "false" -> false; else -> null }
    else -> null
}
