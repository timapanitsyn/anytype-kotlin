package com.anytypeio.anytype.middleware.mappers

import anytype.model.ChatMessage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscussionMessageFlagsMapperTest {
    @Test
    fun viewerMentionAndTombstoneAreMappedIndependently() {
        val mention = ChatMessage(hasMention = true, read = true, mentionRead = false).core()
        assertTrue(mention.hasMention)
        assertTrue(mention.read)
        assertFalse(mention.mentionRead)
        assertFalse(mention.deleted)

        val tombstone = ChatMessage(deleted = true, mentionRead = true).core()
        assertTrue(tombstone.deleted)
        assertTrue(tombstone.mentionRead)
        assertFalse(tombstone.hasMention)
    }

    @Test
    fun absentFlagsKeepTheirProto3Defaults() {
        val message = ChatMessage().core()
        assertFalse(message.hasMention)
        assertFalse(message.deleted)
    }
}
