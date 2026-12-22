package com.anytypeio.anytype.ui.discussions

import com.anytypeio.anytype.core_models.Block
import com.anytypeio.anytype.core_models.chats.Chat
import org.junit.Test
import kotlin.test.assertEquals

class SpaceDiscussionsPersonalStateTest {
    private val me = setOf("account", "participant")
    private fun message(creator: String, mention: String? = null, read: Boolean = false): Chat.Message =
        Chat.Message.newWithBlocks("comment", marks = mention?.let {
            listOf(Block.Content.Text.Mark(0..1, Block.Content.Text.Mark.Type.MENTION, it))
        }.orEmpty()).copy(creator = creator, read = read)

    @Test fun `mention targets participant id and uses mention read flag`() {
        val incoming = message("other", "participant", read = true)
        assertEquals(PersonalMessageState(false, true, true), classifyDiscussionMessage(incoming, null, me, null))
        assertEquals(PersonalMessageState(false, true, false), classifyDiscussionMessage(incoming.copy(mentionRead = true), null, me, null))
        assertEquals(PersonalMessageState(false, true, true), classifyDiscussionMessage(incoming.copy(read = false, mentionRead = true), null, me, null))
    }

    @Test fun `reply to own message and manual read overrides`() {
        val incoming = message("other", read = true)
        val parent = message("account")
        assertEquals(PersonalMessageState(false, true, false), classifyDiscussionMessage(incoming, parent, me, null))
        assertEquals(PersonalMessageState(false, true, true), classifyDiscussionMessage(incoming, parent, me, false))
        assertEquals(PersonalMessageState(false, true, false), classifyDiscussionMessage(incoming.copy(read = false), parent, me, true))
    }

    @Test fun `own message stays sent and ordinary unrelated message stays outside inbox`() {
        assertEquals(PersonalMessageState(true, false, false), classifyDiscussionMessage(message("account", "participant"), null, me, false))
        assertEquals(PersonalMessageState(false, false, true), classifyDiscussionMessage(message("other"), message("another"), me, null))
    }
}
