package com.anytypeio.anytype.ui.discussions

import com.anytypeio.anytype.core_models.Block
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.core_models.chats.Chat
import com.anytypeio.anytype.core_models.ui.ObjectIcon
import org.junit.Test
import kotlin.test.assertEquals

class SpaceDiscussionsPersonalStateTest {
    private val account = "account"
    private val participants = setOf("_participant_space_account", "participant")
    private fun message(creator: String, mention: String? = null, read: Boolean = false): Chat.Message =
        Chat.Message.newWithBlocks("comment", marks = mention?.let {
            listOf(Block.Content.Text.Mark(0..1, Block.Content.Text.Mark.Type.MENTION, it))
        }.orEmpty()).copy(creator = creator, read = read)

    @Test fun `server mention controls native unread and participant marks can establish membership`() {
        val incoming = message("other", read = true).copy(hasMention = true)
        assertEquals(PersonalMessageState(false, true, true), classify(incoming))
        assertEquals(PersonalMessageState(false, true, false), classify(incoming.copy(mentionRead = true)))
        assertEquals(PersonalMessageState(false, true, true), classify(incoming.copy(read = false, mentionRead = true)))
        assertEquals(PersonalMessageState(false, true, false), classify(message("other", "participant", read = true)))
        assertEquals(PersonalMessageState(false, true, true), classify(message("other", "_participant_space_account")))
        for (target in listOf("another", "all", "_participant_otherSpace_account", account)) {
            assertEquals(PersonalMessageState(false, false, true), classify(message("other", target)))
        }
    }

    @Test fun `reply to own message and manual read overrides`() {
        val incoming = message("other", read = true).copy(replyToMessageId = "parent")
        val parent = message(account).copy(id = "parent", deleted = true)
        assertEquals(PersonalMessageState(false, true, false), classify(incoming, parent))
        assertEquals(PersonalMessageState(false, true, true), classify(incoming, parent, read = false))
        assertEquals(PersonalMessageState(false, true, false), classify(incoming.copy(read = false), parent, read = true))
        assertEquals(PersonalMessageState(false, false, false), classify(incoming, parent.copy(creator = "participant")))
        assertEquals(PersonalMessageState(false, false, false), classify(incoming, parent.copy(id = "different")))
    }

    @Test fun `own message stays sent and ordinary unrelated message stays outside inbox`() {
        val assigned = source(discussion = true, "assignee" to listOf(account))
        assertEquals(PersonalMessageState(true, false, false), classify(message(account, "participant"), read = false, source = assigned))
        assertEquals(PersonalMessageState(false, false, false),
            classify(message("other").copy(deleted = true, hasMention = true), read = false, source = assigned))
        assertEquals(PersonalMessageState(false, false, true), classify(message("other")))
    }

    @Test fun `creation and assignment apply to object comments with either id form`() {
        for (relation in listOf("createdBy", Relations.CREATOR, "assignee")) {
            for (value in listOf(account, listOf("another", "_participant_space_account"), listOf("participant"))) {
                val owner = source(discussion = true, relation to value)
                val chat = source(discussion = false, relation to value)
                val comment = message("other")
                assertEquals(PersonalMessageState(false, true, true), classify(comment, source = owner))
                assertEquals(PersonalMessageState(false, false, true), classify(comment, source = chat))
                assertEquals(PersonalMessageState(false, true, false), classify(comment, read = true, source = owner))
            }
        }
    }

    @Test fun `header count only follows unread catalog membership`() {
        val msg = message("other").copy(id = "comment")
        fun entry(source: DiscussionsSource, read: Boolean? = null): DiscussionsEntry {
            val personal = classify(msg, read = read, source = source)
            return DiscussionsEntry(source, msg, "", ObjectIcon.Profile.Avatar(""), personal.mine,
                personal.incoming, personal.unread, "comment", null, emptyList())
        }
        val unrelated = source(discussion = true, "assignee" to listOf("other"))
        val assigned = source(discussion = true, "assignee" to listOf(account))
        assertEquals(0, DiscussionsState(entries = listOf(entry(unrelated))).unreadCount)
        val state = DiscussionsState(entries = listOf(entry(assigned), entry(unrelated)))
        assertEquals(1, state.unreadCount)
        assertEquals(listOf(entry(assigned)), state.filtered)
        assertEquals(2, state.copy(tab = DiscussionsTab.ALL).filtered.size)
        assertEquals(0, state.copy(entries = listOf(entry(assigned, read = true))).unreadCount)
    }

    private fun source(discussion: Boolean, vararg fields: Pair<String, Any>) =
        DiscussionsSource("chat", ObjectWrapper.Basic(mapOf(*fields)), discussion, ObjectIcon.Profile.Avatar(""))

    private fun classify(
        message: Chat.Message,
        parent: Chat.Message? = null,
        read: Boolean? = null,
        source: DiscussionsSource? = null
    ) = classifyDiscussionMessage(message, parent, account, participants, read, source?.responsibleIds.orEmpty())
}
