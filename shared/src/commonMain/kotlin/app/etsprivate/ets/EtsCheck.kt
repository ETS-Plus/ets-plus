package app.etsprivate.ets

import app.etsprivate.platform.PlatformContext
import kotlinx.coroutines.CancellationException

object EtsCheck {
    suspend fun run(context: PlatformContext): Boolean {
        val done = GradesSync.syncOnce(context)

        attempt { FinalExams.refresh(context) }
        attempt { Moodle.refreshDue(context) }
        attempt { ClassWatch.check(context) }
        attempt { CourseReviews.check(context) }
        attempt { Notices.refresh(context) }
        return done
    }

    private suspend fun attempt(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}
