package com.anytypeio.anytype.device

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.ui.main.MainActivity

internal data class ChatNotificationTarget(
    val space: Id,
    val chat: Id,
    val message: Id?,
    val chatName: String? = null
)

private const val EXTRA_CHAT_NAME = "com.anytype.CHAT_NAME"

internal fun ChatNotificationTarget.toIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).apply {
        action = AnytypePushService.ACTION_OPEN_CHAT
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        // PendingIntent identity ignores extras. The full route keeps different
        // messages distinct even when their hash codes collide.
        data = Uri.Builder().scheme("anytype-notification").authority("chat")
            .appendPath(space).appendPath(chat)
            .apply { message?.let { appendPath(it) } }
            .build()
        putExtra(Relations.CHAT_ID, chat)
        putExtra(Relations.SPACE_ID, space)
        message?.let { putExtra(AnytypePushService.EXTRA_MESSAGE_ID, it) }
        chatName?.let { putExtra(EXTRA_CHAT_NAME, it) }
    }

internal fun Intent.takeChatNotificationTarget(): ChatNotificationTarget? {
    if (action != AnytypePushService.ACTION_OPEN_CHAT) return null
    val space = getStringExtra(Relations.SPACE_ID)
    val chat = getStringExtra(Relations.CHAT_ID)
    val message = getStringExtra(AnytypePushService.EXTRA_MESSAGE_ID)?.takeIf { it.isNotBlank() }
    val chatName = getStringExtra(EXTRA_CHAT_NAME)?.takeIf { it.isNotBlank() }
    action = null
    data = null
    removeExtra(Relations.SPACE_ID)
    removeExtra(Relations.CHAT_ID)
    removeExtra(AnytypePushService.EXTRA_MESSAGE_ID)
    removeExtra(EXTRA_CHAT_NAME)
    if (space.isNullOrBlank() || chat.isNullOrBlank()) return null
    return ChatNotificationTarget(space, chat, message, chatName)
}
