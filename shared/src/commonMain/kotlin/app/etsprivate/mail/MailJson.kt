package app.etsprivate.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.etsprivate.cache.mapObjects
import app.etsprivate.cache.putOrBlank
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.res.getString

fun encodeMailMessages(messages: List<MailMessage>): String = JSONArray(
    messages.map {
        JSONObject().put("uid", it.uid).put("subject", it.subject).put("from", it.from)
            .put("date", it.date).put("isRead", it.isRead).put("hasAttachment", it.hasAttachment)
            .put("fromAddress", it.fromAddress).put("isStarred", it.isStarred).put("preview", it.preview)
    },
).toString()

fun decodeMailMessages(json: String): List<MailMessage> = JSONArray(json).mapObjects {
    MailMessage(
        it.getLong("uid"), it.getString("subject"), it.getString("from"), it.getLong("date"),
        it.optBoolean("isRead", true), it.optBoolean("hasAttachment", false),
        it.optString("fromAddress"), it.optBoolean("isStarred", false), it.optString("preview"),
    )
}

private fun MailAddress.toJson(): JSONObject = JSONObject().put("name", name).put("address", address)

private fun addressFromJson(o: JSONObject) = MailAddress(o.getString("name"), o.getString("address"))

fun encodeBody(body: MailBody): String {
    val o = JSONObject().put("text", body.text).put("html", body.html ?: "")
    body.from?.let { o.put("from", it.toJson()) }
    o.put("to", JSONArray(body.to.map { it.toJson() }))
    o.put("cc", JSONArray(body.cc.map { it.toJson() }))
    o.put("bcc", JSONArray(body.bcc.map { it.toJson() }))
    o.putOrBlank("messageId", body.messageId)
    o.put(
        "attachments",
        JSONArray(body.attachments.map { JSONObject().put("filename", it.filename).put("mimeType", it.mimeType).put("sizeBytes", it.sizeBytes).put("path", it.path) }),
    )
    val inlineImages = JSONObject()
    body.inlineImages.forEach { (cid, image) -> inlineImages.put(cid, JSONObject().put("mimeType", image.mimeType).put("base64", image.base64)) }
    o.put("inlineImages", inlineImages)
    return o.toString()
}

fun decodeBody(json: String): MailBody {
    val o = JSONObject(json)
    val inlineImagesObj = o.optJSONObject("inlineImages")
    val inlineImages = inlineImagesObj?.keys()?.asSequence()?.associateWith { cid ->
        val entry = inlineImagesObj.getJSONObject(cid)
        MailInlineImage(entry.getString("mimeType"), entry.getString("base64"))
    }.orEmpty()
    return MailBody(
        text = o.getString("text"),
        html = o.getString("html").ifBlank { null },
        from = o.optJSONObject("from")?.let { addressFromJson(it) },
        to = o.optJSONArray("to")?.mapObjects { addressFromJson(it) }.orEmpty(),
        cc = o.optJSONArray("cc")?.mapObjects { addressFromJson(it) }.orEmpty(),
        bcc = o.optJSONArray("bcc")?.mapObjects { addressFromJson(it) }.orEmpty(),
        attachments = o.optJSONArray("attachments")?.mapObjects {
            MailAttachment(it.getString("filename"), it.getString("mimeType"), it.getLong("sizeBytes"), it.getString("path"))
        }.orEmpty(),
        inlineImages = inlineImages,
        messageId = o.optString("messageId").ifBlank { null },
    )
}
