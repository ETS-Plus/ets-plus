package app.etsprivate.mail

import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.Lock
import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.Storage
import app.etsprivate.platform.joinPath
import app.etsprivate.platform.withLock
import app.etsprivate.time.nowMillis
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

data class UnsentDraft(
    val id: String,
    val email: String,
    val to: List<String>,
    val cc: List<String>,
    val bcc: List<String>,
    val subject: String,

    val body: String,
    val html: String?,
    val files: List<OutgoingAttachment> = emptyList(),

    val replacesFolder: String? = null,
    val replacesUid: Long? = null,
) {
    fun messageId(): String {
        val said = listOf(to, cc, bcc, subject, body, html, files.map { it.filename to it.bytes.contentHashCode() })
        return "<$id.${said.hashCode().toUInt().toString(16)}@etsplus.invalid>"
    }
}

@OptIn(ExperimentalEncodingApi::class)
object UnsentDrafts {
    private const val DIRECTORY = "unsent-drafts"
    private const val MESSAGE = "message.json"

    private val open = mutableSetOf<String>()

    private val finished = mutableSetOf<String>()

    private val files = Lock()

    private val root get() = joinPath(Storage.filesDir(), DIRECTORY)

    fun open(id: String) = files.withLock { open += id }

    fun close(id: String) = files.withLock { open -= id }

    fun write(directory: String, draft: UnsentDraft): Unit = files.withLock {
        if (draft.id in finished) return
        val folder = joinPath(directory, draft.id)
        val kept = Storage.list(folder).toSet()
        val attached = draft.files.map { file ->
            val name = "${file.bytes.size}-${file.bytes.contentHashCode()}"
            if (name !in kept) replace(folder, name, Base64.encode(file.bytes))
            JSONObject().put("file", name).put("filename", file.filename).put("mimeType", file.mimeType)
        }
        val json = JSONObject()
            .put("email", draft.email)
            .put("to", JSONArray(draft.to)).put("cc", JSONArray(draft.cc)).put("bcc", JSONArray(draft.bcc))
            .put("subject", draft.subject).put("body", draft.body)
            .putOpt("html", draft.html)
            .put("files", JSONArray(attached))
            .putOpt("replacesFolder", draft.replacesFolder)
            .putOpt("replacesUid", draft.replacesUid)
        replace(folder, MESSAGE, json.toString())
    }

    private fun replace(folder: String, name: String, text: String) {
        val fresh = joinPath(folder, "$name.new")
        Storage.write(fresh, text)
        Storage.rename(fresh, joinPath(folder, name))
        val there = Storage.list(folder)
        check(name in there && "$name.new" !in there) { "could not write $name" }
    }

    fun read(directory: String, id: String): UnsentDraft? = files.withLock {
        runCatching {
            val folder = joinPath(directory, id)
            val json = JSONObject(Storage.read(joinPath(folder, MESSAGE))!!)
            fun strings(key: String) = json.getJSONArray(key).let { list -> (0 until list.length()).map { list.getString(it) } }
            val attached = json.getJSONArray("files")
            UnsentDraft(
                id = id,
                email = json.getString("email"),
                to = strings("to"), cc = strings("cc"), bcc = strings("bcc"),
                subject = json.getString("subject"),
                body = json.getString("body"),
                html = if (json.has("html")) json.getString("html") else null,
                files = (0 until attached.length()).map { attached.getJSONObject(it) }.map {
                    OutgoingAttachment(it.getString("filename"), it.getString("mimeType"), Base64.decode(Storage.read(joinPath(folder, it.getString("file")))!!))
                },
                replacesFolder = if (json.has("replacesFolder")) json.getString("replacesFolder") else null,
                replacesUid = if (json.has("replacesUid")) json.getLong("replacesUid") else null,
            )
        }.getOrNull()
    }

    fun empty(directory: String, id: String) = files.withLock { Storage.delete(joinPath(directory, id)) }

    fun finish(directory: String, id: String) = files.withLock {
        finished += id
        empty(directory, id)
    }

    fun write(context: Context, draft: UnsentDraft) = write(root, draft)
    fun empty(context: Context, id: String) = empty(root, id)
    fun finish(context: Context, id: String) = finish(root, id)

    private val delivering = Lock()

    fun deliver(context: Context, draft: UnsentDraft, accessToken: String): Pair<String, Long>? = delivering.withLock {
        if (files.withLock { draft.id in finished }) return null
        val email = draft.email
        val saved = OutlookImap.saveDraft(
            email, accessToken, draft.to, draft.cc, draft.bcc, draft.subject, draft.body, draft.html, draft.files, draft.messageId(),
        )
        finish(context, draft.id)
        if (draft.replacesFolder != null && draft.replacesUid != null) {
            runCatching { OutlookImap.deleteMessages(email, accessToken, draft.replacesFolder, listOf(draft.replacesUid)) }
        }
        saved
    }

    private val refused = mutableMapOf<String, Pair<Int, Long>>()
    private var offering = false

    private fun due(id: String): Boolean {
        val (times, last) = refused[id] ?: return true
        return nowMillis() - last > 60_000L shl minOf(times - 1, 9)
    }

    fun deliverAll(context: Context, email: String, accessToken: String): Int {
        files.withLock { if (offering) return 0 else offering = true }
        try {
            val root = root
            return files.withLock { Storage.list(root).filter { it !in open && due(it) } }.count { id ->
                val draft = read(root, id)?.takeIf { it.email == email } ?: return@count false
                runCatching { deliver(context, draft, accessToken) }
                    .onFailure { files.withLock { refused[id] = (refused[id]?.first ?: 0) + 1 to nowMillis() } }
                    .isSuccess
            }
        } finally {
            files.withLock { offering = false }
        }
    }

    fun clear(context: Context) {
        Storage.list(root).forEach { finish(context, it) }
    }
}
