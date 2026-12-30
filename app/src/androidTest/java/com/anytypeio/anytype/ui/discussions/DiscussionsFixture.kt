package com.anytypeio.anytype.ui.discussions

import com.anytypeio.anytype.core_models.Block
import com.anytypeio.anytype.core_models.ObjectType
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.core_models.Struct
import com.anytypeio.anytype.core_models.chats.Chat
import com.anytypeio.anytype.core_models.primitives.SpaceId
import com.anytypeio.anytype.domain.multiplayer.GetCurrentParticipantId
import com.anytypeio.anytype.feature_discussions.presentation.DiscussionView
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object DiscussionsFixture {
    const val taskTitle = "Уточнить обмеры раздевалок"
    const val taskChat = "locker-room-comments"
    const val account = "discussion-preview-ilya"
    const val threadReply = "Завтра утром буду на объекте. Сниму глубину ниши у душевых и размеры между стенами после плитки. Если замеры разойдутся с планом, отмечу это на поэтажке и приложу фото."
    const val taskUpdate = "@Илья Серов, отметила на плане проход у входа. На проверку осталась только ниша у душевых."

    val space = SpaceId("discussion-preview-fitness-club")
    private val dateFormat = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.forLanguageTag("ru-RU"))
    private val timeZone = ZoneId.systemDefault()
    private val maria = Person("maria", "Мария Котова")
    private val ilya = Person(account, "Илья Серов")
    private val anna = Person("anna", "Анна Волкова")
    private val people = listOf(maria, ilya, anna).associateBy { it.id }

    val participants = people.values.map { person ->
        ObjectWrapper.SpaceMember(
            mapOf(
                Relations.ID to GetCurrentParticipantId.participantId(space, person.id),
                Relations.IDENTITY to person.id,
                Relations.NAME to person.name,
                Relations.SPACE_ID to space.id
            )
        )
    }

    val objects = listOf(
        source("locker-room-task", taskTitle, ObjectType.Layout.TODO) + (Relations.DISCUSSION_ID to taskChat),
        source("lighting-plan", "Схема освещения ресепшена", ObjectType.Layout.BASIC) +
            mapOf(Relations.DISCUSSION_ID to "lighting-comments", Relations.ICON_EMOJI to "💡")
    )
    val chats = listOf(
        source("site-chat", "Выезд на объект", ObjectType.Layout.CHAT_DERIVED) + (Relations.ICON_EMOJI to "📐")
    )

    val taskMessages = listOf(
        message("task-1", maria, 10, 42,
            "В женской раздевалке перепроверила нишу у входа — чистый размер 1240 мм.",
            read = true),
        message("task-2", ilya, 11, 8,
            "Спасибо. Тогда шкафчики оставляем в два ряда. Проверь ещё глубину ниши у душевых, чтобы заложить проход.",
            replyTo = "task-1"),
        message("task-3", anna, 11, 26, threadReply, replyTo = "task-2"),
        message("task-4", maria, 11, 42, taskUpdate, mentionsViewer = true)
    )
    val messages = mapOf(
        taskChat to taskMessages,
        "lighting-comments" to listOf(
            message("light-1", ilya, 9, 15, "Передвинуть подвесы ближе к центру стойки."),
            message("light-2", maria, 10, 35,
                "Сместила подвесы на 300 мм. Проверь, пожалуйста, привязку к стойке.",
                replyTo = "light-1")
        ),
        "site-chat" to listOf(
            message("chat-1", maria, 9, 30, "Пропуска лежат у охраны. Вход со двора.", read = true),
            message("chat-2", anna, 10, 8,
                "@Илья Серов, сможешь завтра открыть техническое помещение к 9:00?",
                mentionsViewer = true)
        )
    )

    val taskComments: List<DiscussionView> = buildList {
        taskMessages.forEachIndexed { index, message ->
            val person = people.getValue(message.creator)
            val content = commentContent(requireNotNull(message.content))
            val timestamp = message.createdAt * 1000
            val date = dateFormat.format(Instant.ofEpochSecond(message.createdAt).atZone(timeZone))
            val avatar = DiscussionView.Avatar.Initials(person.name.take(1))
            when (index) {
                0 -> add(DiscussionView.Comment(
                    id = message.id, content = content, author = person.name, creator = person.id,
                    timestamp = timestamp, formattedDate = date, avatar = avatar, replyCount = 2,
                    reactions = listOf(DiscussionView.Reaction("👍", 2, isSelected = true))
                ))
                1, 2 -> {
                    if (index == 2) add(DiscussionView.ReplyDivider(message.id, depth = index))
                    add(DiscussionView.Reply(
                        id = message.id, content = content, author = person.name, creator = person.id,
                        timestamp = timestamp, formattedDate = date, avatar = avatar, depth = index,
                        isOwn = person == ilya
                    ))
                }
                else -> {
                    add(DiscussionView.ThreadDivider(taskMessages.first().id))
                    add(DiscussionView.Comment(
                        id = message.id, content = content, author = person.name, creator = person.id,
                        timestamp = timestamp, formattedDate = date, avatar = avatar
                    ))
                }
            }
        }
    }

    private fun source(id: String, name: String, layout: ObjectType.Layout): Struct = mapOf(
        Relations.ID to id,
        Relations.NAME to name,
        Relations.LAYOUT to layout.code.toDouble(),
        Relations.SPACE_ID to space.id
    )

    private fun message(
        id: String,
        person: Person,
        hour: Int,
        minute: Int,
        text: String,
        replyTo: String? = null,
        mentionsViewer: Boolean = false,
        read: Boolean = false
    ): Chat.Message {
        val timestamp = LocalDateTime.of(2026, 12, 30, hour, minute).atZone(timeZone).toEpochSecond()
        val marks = if (mentionsViewer) listOf(
            Block.Content.Text.Mark(
                type = Block.Content.Text.Mark.Type.MENTION,
                param = GetCurrentParticipantId.participantId(space, account),
                range = 0..ilya.name.length + 1
            )
        ) else emptyList()
        return Chat.Message(
            id = id,
            order = id,
            creator = person.id,
            createdAt = timestamp,
            modifiedAt = timestamp,
            content = Chat.Message.Content(text = text, marks = marks),
            replyToMessageId = replyTo,
            read = read,
            mentionRead = read,
            synced = true
        )
    }

    private fun commentContent(content: Chat.Message.Content): DiscussionView.Content {
        val text = content.text
        val mention = content.marks.singleOrNull()
        val parts = if (mention == null) listOf(DiscussionView.Content.Part(text)) else listOf(
            DiscussionView.Content.Part(text.substring(0, mention.range.last), listOf(mention)),
            DiscussionView.Content.Part(text.substring(mention.range.last))
        )
        return DiscussionView.Content(text, parts)
    }

    private data class Person(val id: String, val name: String)
}
