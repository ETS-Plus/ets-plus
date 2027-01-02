package app.etsprivate.mail

import android.net.Uri
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReadAttachmentTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun aPathIsRefusedAndASharedFileIsRead() {
        val secret = File(context.filesDir, "secret").apply { writeText("private") }
        assertNull(androidReadAttachment(context, Uri.fromFile(secret)))

        val shared = Uri.parse("content://another.app/file")
        shadowOf(context.contentResolver).registerInputStream(shared, "hello".byteInputStream())
        assertArrayEquals("hello".toByteArray(), androidReadAttachment(context, shared)?.bytes)
    }
}
