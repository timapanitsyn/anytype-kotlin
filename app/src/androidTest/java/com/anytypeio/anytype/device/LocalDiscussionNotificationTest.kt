package com.anytypeio.anytype.device

import android.app.NotificationManager
import android.app.PendingIntent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.core_models.DecryptedPushContent
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

@RunWith(AndroidJUnit4::class)
class LocalDiscussionNotificationTest {
    @Test
    fun notificationShadeReceivesSeparateCommentAndReplyTapTargets() = runBlocking {
        assumeTrue(
            "Enable explicitly with -e verifyLocalDiscussionNotification true",
            InstrumentationRegistry.getArguments().getString("verifyLocalDiscussionNotification") == "true"
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue("Grant the target app permission to post notifications", manager.areNotificationsEnabled())
        val group = "discussion-test-${UUID.randomUUID()}"
        val space = "test-space-$group"
        val builder = NotificationBuilderImpl(
            context = context,
            notificationManager = manager,
            resourceProvider = mock { on { getAttachmentText() } doReturn "[attachment]" },
            urlBuilder = mock(),
            spaceViewSubscriptionContainer = mock(),
            chatsDetailsSubscriptionContainer = mock()
        )
        val comment = DecryptedPushContent.Message(
            chatId = "test-discussion",
            msgId = "comment-$group",
            text = "Local test comment",
            spaceName = "Local discussion test",
            senderName = "Test sender",
            hasAttachments = false,
            chatName = "Local test task"
        )
        val reply = comment.copy(msgId = "reply-$group", text = "Local test reply")

        try {
            builder.buildAndNotify(comment, space, group)
            builder.buildAndNotify(reply, space, group)
            val deadline = SystemClock.elapsedRealtime() + 5_000
            var notifications = manager.activeNotifications.filter { it.tag == group }
            while (notifications.size < 2 && SystemClock.elapsedRealtime() < deadline) {
                SystemClock.sleep(50)
                notifications = manager.activeNotifications.filter { it.tag == group }
            }
            assertEquals(2, notifications.size)

            val commentTap = notifications.single { it.id == comment.msgId.hashCode() }.notification.contentIntent
            val replyTap = notifications.single { it.id == reply.msgId.hashCode() }.notification.contentIntent
            assertNotEquals(commentTap, replyTap)
            listOf(comment to commentTap, reply to replyTap).forEach { (message, actualTap) ->
                val target = ChatNotificationTarget(space, message.chatId, message.msgId, message.chatName)
                val expectedTap = PendingIntent.getActivity(
                    context, 0, target.toIntent(context), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                assertNotNull(expectedTap)
                assertEquals(expectedTap, actualTap)
            }
        } finally {
            builder.clearNotificationsByGroupId(group)
            builder.clearNotificationChannel(space, comment.chatId)
        }
    }
}
