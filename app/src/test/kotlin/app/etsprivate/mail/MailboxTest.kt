package app.etsprivate.mail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.etsprivate.auth.TokenSet
import app.etsprivate.cache.MemoryCache
import app.etsprivate.demo.DemoAnswers
import app.etsprivate.demo.DemoState
import app.etsprivate.mail.proto.ImapMailbox
import app.etsprivate.settings.MailSwipeAction
import app.etsprivate.settings.Settings
import app.etsprivate.ui.AppFeedback
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MailboxTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val server = FakeMailServer()
    private val realBox = OutlookImap.box
    private lateinit var mailbox: Mailbox
    private lateinit var scope: CoroutineScope

    private val subjects get() = mailbox.messages.map { it.subject }
    private fun uid(subject: String) = mailbox.messages.first { it.subject == subject }.uid
    private fun FakeMailServer.Box.subjects() = messages.values.map { it.subject }
    private fun until(done: () -> Boolean) = rule.waitUntil(5_000) { done() }
    private fun undo() {
        until { AppFeedback.hostState.currentSnackbarData?.visuals?.actionLabel != null }
        rule.runOnIdle { AppFeedback.hostState.currentSnackbarData?.performAction() }
    }

    @Before fun openTheInbox() {
        OutlookImap.box = ImapMailbox("127.0.0.1", server.port, tls = false)
        listOf("Welcome", "Exam room", "Lost keys").forEachIndexed { i, subject ->
            server.inbox.add(FakeMailServer.Kept("<$i@x>", "Prof <prof@x.ca>", subject, "Words of $subject", day = i + 1))
        }
        MemoryCache.put(FOLDER_KEY, null)

        DemoState.answers = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(DemoAnswers::class.java)) { _, _, _ -> "demo" } as DemoAnswers
        rule.setContent {
            scope = rememberCoroutineScope()
            val list = rememberLazyListState()
            mailbox = remember { Mailbox(rule.activity, scope, list) }
            LazyColumn(state = list) { items(mailbox.messages) { Text(it.subject) } }
        }
        rule.runOnIdle {
            DemoState.answers = null

            mailbox.signIn(TokenSet("token", null, null, "me${server.port}@x.ca"))
            scope.launch { mailbox.loadFolders(); mailbox.load() }
        }
        until { mailbox.unreadCounts["INBOX"] == 3 && mailbox.messages.all { it.preview.isNotBlank() } }
    }

    @After fun close() {
        DemoState.answers = null
        OutlookImap.box = realBox
        server.close()
    }

    @Test fun `the inbox opens newest first with its first words`() {
        assertEquals(listOf("Lost keys", "Exam room", "Welcome"), subjects)
        assertEquals("Words of Lost keys", mailbox.messages.first().preview)
        assertEquals(MailFolderRole.TRASH, mailbox.folderNamed("Deleted Items").role)
    }

    @Test fun `a deleted message goes to the trash and Undo brings it back`() {
        rule.runOnIdle { mailbox.delete(setOf(uid("Exam room"))) }
        until { subjects == listOf("Lost keys", "Welcome") }
        assertEquals(listOf("Exam room"), server.trash.subjects())
        assertEquals(listOf("Welcome", "Lost keys"), server.inbox.subjects())
        undo()
        until { server.trash.messages.isEmpty() && server.inbox.messages.size == 3 }
        until { mailbox.busyUids.isEmpty() && uid("Exam room") == 4L }
        assertEquals(listOf("Lost keys", "Exam room", "Welcome"), subjects)
    }

    @Test fun `messages move together to the folder chosen, and to the archive`() {
        rule.runOnIdle { mailbox.move(setOf(uid("Exam room"), uid("Welcome")), mailbox.folderNamed("LOG100")) }
        until { subjects == listOf("Lost keys") }
        assertEquals(listOf("Welcome", "Exam room"), server.courses.subjects())
        rule.runOnIdle { mailbox.archive(setOf(uid("Lost keys"))) }
        until { subjects.isEmpty() }
        assertEquals(listOf("Lost keys"), server.archive.subjects())
        assertTrue(server.inbox.messages.isEmpty())
    }

    @Test fun `archiving from the archive or the trash puts the message back in the inbox`() {
        rule.runOnIdle { mailbox.archive(setOf(uid("Lost keys"))) }
        until { subjects == listOf("Exam room", "Welcome") }
        rule.runOnIdle { mailbox.delete(setOf(uid("Exam room"))) }
        until { subjects == listOf("Welcome") && mailbox.busyUids.isEmpty() }
        listOf("Archive" to "Lost keys", "Deleted Items" to "Exam room").forEach { (name, subject) ->
            rule.runOnIdle { mailbox.openFolder(name); scope.launch { mailbox.load() } }
            until { subjects == listOf(subject) && !mailbox.loading }
            rule.runOnIdle { mailbox.archive(setOf(uid(subject))) }
            until { subjects.isEmpty() && mailbox.busyUids.isEmpty() }
        }
        assertEquals(listOf("Welcome", "Lost keys", "Exam room"), server.inbox.subjects())
        assertTrue(server.archive.messages.isEmpty() && server.trash.messages.isEmpty())
    }

    @Test fun `swipe actions changed in Settings apply on the way back`() {
        rule.runOnIdle {
            Settings.setMailSwipeLeft(rule.activity, MailSwipeAction.TOGGLE_READ)
            mailbox.readSettings()
        }
        assertEquals(MailSwipeAction.TOGGLE_READ, mailbox.swipes.first)
        rule.runOnIdle { Settings.setMailSwipeEnabled(rule.activity, false); mailbox.readSettings() }
        assertEquals(MailSwipeAction.NONE to MailSwipeAction.NONE, mailbox.swipes)
    }

    @Test fun `in the trash it asks first, then deletes only that one for good`() {
        rule.runOnIdle { mailbox.delete(setOf(uid("Exam room"), uid("Welcome"))) }
        until { server.trash.messages.size == 2 && mailbox.busyUids.isEmpty() }
        rule.runOnIdle {
            mailbox.openFolder("Deleted Items")
            scope.launch { mailbox.load() }
        }
        until { mailbox.messages.size == 2 && !mailbox.loading }
        rule.runOnIdle { mailbox.delete(setOf(uid("Welcome"))) }
        assertEquals(2, server.trash.messages.size)
        rule.runOnIdle { mailbox.deleteForever() }
        until { subjects == listOf("Exam room") }
        assertEquals(listOf("Exam room"), server.trash.subjects())
        rule.runOnIdle { mailbox.empty() }
        until { mailbox.messages.isEmpty() }
        assertTrue(server.trash.messages.isEmpty())
        assertEquals(listOf("Lost keys"), server.inbox.subjects())
    }

    @Test fun `opening reads it, and a star stays on the server`() {
        val message = mailbox.messages.first { it.subject == "Welcome" }
        rule.runOnIdle {
            mailbox.open(message)
            mailbox.toggleStar(message)
        }
        until { mailbox.unreadCounts["INBOX"] == 2 && server.inbox.messages.getValue(message.uid).flags == mutableSetOf("\\Seen", "\\Flagged") }
        assertTrue(mailbox.latest(message).isRead && mailbox.latest(message).isStarred)
    }

    @Test fun `a message found by search leaves the results once deleted`() {
        rule.runOnIdle {
            mailbox.search.type("words of exam")
            scope.launch { mailbox.searchServer() }
        }
        until { mailbox.search.results?.map { it.subject } == listOf("Exam room") && !mailbox.search.running }
        rule.runOnIdle { mailbox.delete(setOf(uid("Exam room"))) }
        until { mailbox.search.results?.isEmpty() == true }
        assertEquals(listOf("Exam room"), server.trash.subjects())
    }
}
