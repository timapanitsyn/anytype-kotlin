package com.anytypeio.anytype.ui.discussions

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anytypeio.anytype.core_models.Block
import com.anytypeio.anytype.core_models.Command
import com.anytypeio.anytype.core_models.DVFilter
import com.anytypeio.anytype.core_models.DVFilterCondition
import com.anytypeio.anytype.core_models.Event
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.ObjectType
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.core_models.chats.Chat
import com.anytypeio.anytype.core_models.primitives.SpaceId
import com.anytypeio.anytype.core_models.ui.ObjectIcon
import com.anytypeio.anytype.core_models.ui.objectIcon
import com.anytypeio.anytype.di.feature.search.SearchV2Dependencies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Counts known from the local history; a missing entry means history has not loaded. */
object SpaceDiscussionsCount {
    private val known = MutableStateFlow<Map<Pair<Id, Id>, Int>>(emptyMap())
    val counts = known.asStateFlow()

    fun set(account: Id, space: Id, count: Int) {
        known.value = known.value + ((account to space) to count)
    }
}

internal enum class DiscussionsTab { INBOX, SENT, ALL }
internal data class DiscussionsSource(val chat: Id, val owner: ObjectWrapper.Basic, val discussion: Boolean, val icon: ObjectIcon)
internal data class DiscussionsEntry(
    val source: DiscussionsSource, val message: Chat.Message,
    val author: String, val avatar: ObjectIcon, val mine: Boolean,
    val incoming: Boolean, val unread: Boolean, val text: String,
    val quoted: String?, val attachmentNames: List<String>
) {
    val key: String get() = "${source.chat}:${message.id}"
}

internal data class PersonalMessageState(val mine: Boolean, val incoming: Boolean, val unread: Boolean)

internal fun classifyDiscussionMessage(message: Chat.Message, parent: Chat.Message?, myIds: Set<Id>, readOverride: Boolean?): PersonalMessageState {
    val mine = message.creator in myIds
    val marks = message.content?.marks.orEmpty() + message.blocks.filterIsInstance<Chat.Message.MessageBlock.Text>().flatMap { it.marks }
    val mentioned = marks.any { it.type == Block.Content.Text.Mark.Type.MENTION && it.param?.let(myIds::contains) == true }
    val incoming = !mine && (mentioned || parent?.creator?.let(myIds::contains) == true)
    val defaultRead = message.read && (!mentioned || message.mentionRead)
    return PersonalMessageState(mine, incoming, !mine && !(readOverride ?: defaultRead))
}

internal data class DiscussionsState(
    val entries: List<DiscussionsEntry> = emptyList(),
    val tab: DiscussionsTab = DiscussionsTab.INBOX,
    val unreadOnly: Boolean = true,
    val query: String = "",
    val searching: Boolean = false,
    val expanded: Set<Id> = emptySet(),
    val replyKey: String? = null,
    val draft: String = "",
    val sending: Boolean = false,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val sendFailed: Boolean = false,
    val canReply: Boolean = false
) {
    val unreadCount: Int get() = entries.count { it.incoming && it.unread }
    val filtered: List<DiscussionsEntry> get() = entries.filter { entry ->
        val inTab = when (tab) {
            DiscussionsTab.INBOX -> entry.incoming && (!unreadOnly || entry.unread || entry.key == replyKey)
            DiscussionsTab.SENT -> entry.mine
            DiscussionsTab.ALL -> true
        }
        inTab && (query.isBlank() || listOf(entry.author, entry.source.owner.name.orEmpty(), entry.text)
            .plus(entry.attachmentNames).any { it.contains(query.trim(), ignoreCase = true) })
    }
}

internal class SpaceDiscussionsViewModel(
    context: Context,
    private val space: SpaceId,
    private val dependencies: SearchV2Dependencies
) : ViewModel() {
    private val repo = dependencies.repo()
    private val io = dependencies.dispatchers().io
    private val account = dependencies.configStorage().getAccountId().orEmpty()
    private val prefs = context.applicationContext.getSharedPreferences("personal-discussions", Context.MODE_PRIVATE)
    private val scopeKey = "${account}:${space.id}:"
    private val overrides = prefs.getStringSet(scopeKey + "read", emptySet()).orEmpty()
        .associate { it.drop(1) to (it.firstOrNull() == '1') }.toMutableMap()
    private val sources = mutableMapOf<Id, DiscussionsSource>()
    private val messages = mutableMapOf<Id, MutableMap<Id, Chat.Message>>()
    private val completed = mutableSetOf<Id>()
    private val observers = mutableMapOf<Id, Job>()
    private val attachmentNames = mutableMapOf<Id, String>()
    private var loadJob: Job? = null
    private var lastHistoryPublish = 0L
    private val _state = MutableStateFlow(DiscussionsState(unreadOnly = prefs.getBoolean(scopeKey + "unread", true)))
    val state: StateFlow<DiscussionsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            dependencies.participants().observe().collect { publish() }
        }
        viewModelScope.launch {
            dependencies.userPermissionProvider().observe(space).collect { permission ->
                _state.value = _state.value.copy(canReply = permission?.isOwnerOrEditor() == true)
            }
        }
        refresh()
    }

    fun refresh(background: Boolean = false) {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = !background || _state.value.loading)
            var failed = false
            var changed = false
            try {
                val found = withContext(io) { discoverSources() }
                changed = sources != found
                sources.keys.toList().filterNot(found::containsKey).forEach { chat ->
                    observers.remove(chat)?.cancel()
                    sources.remove(chat)
                    messages.remove(chat)
                    completed.remove(chat)
                }
                sources.putAll(found)
                for ((chat, source) in found) {
                    observe(chat)
                    try { if (loadHistory(source)) changed = true }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) {
                        failed = true
                        Timber.w(e, "Could not load discussions history for %s", chat)
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                failed = true
                Timber.w(e, "Could not load discussions sources")
            } finally {
                _state.value = _state.value.copy(loading = false, failed = failed)
                if (changed || failed) publish()
            }
        }
    }

    private suspend fun discoverSources(): Map<Id, DiscussionsSource> {
        val found = linkedMapOf<Id, DiscussionsSource>()
        // Both object discussion parents and ordinary chat objects have a space-scoped catalogue.
        for (filter in listOf(
            DVFilter(relation = Relations.DISCUSSION_ID, condition = DVFilterCondition.NOT_EMPTY),
            DVFilter(relation = Relations.LAYOUT, condition = DVFilterCondition.IN,
                value = listOf(ObjectType.Layout.CHAT.code.toDouble(), ObjectType.Layout.CHAT_DERIVED.code.toDouble()))
        )) {
            var offset = 0
            while (true) {
                val page = repo.searchObjects(space = space, filters = listOf(filter), offset = offset,
                    limit = PAGE_SIZE, keys = OBJECT_KEYS)
                if (page.isEmpty()) break
                for (record in page) {
                    val obj = ObjectWrapper.Basic(record)
                    if (!obj.isValid || obj.isDeleted == true || obj.isArchived == true) continue
                    val isChat = obj.layout == ObjectType.Layout.CHAT || obj.layout == ObjectType.Layout.CHAT_DERIVED
                    val discussion = obj.getSingleValue<Id>(Relations.DISCUSSION_ID)
                    val chat = if (isChat) obj.id else discussion?.takeIf { it.isNotBlank() } ?: continue
                    found[chat] = DiscussionsSource(chat, obj, !isChat, obj.objectIcon(dependencies.urlBuilder()))
                }
                if (page.size < PAGE_SIZE) break
                offset += page.size
            }
        }
        dependencies.chatsDetails().get().filter { it.spaceId == space.id && it.isDeleted != true && it.isArchived != true }
            .forEach { obj -> found.putIfAbsent(obj.id, DiscussionsSource(obj.id, obj, false,
                obj.objectIcon(dependencies.urlBuilder()))) }
        return found
    }

    private suspend fun loadHistory(source: DiscussionsSource): Boolean {
        val chat = source.chat
        val existing = messages.getOrPut(chat) { mutableMapOf() }
        val known = if (chat in completed) existing.keys.toSet() else emptySet()
        var before: Id? = null
        var changed = false
        while (true) {
            val response = withContext(io) { repo.getChatMessages(Command.ChatCommand.GetMessages(
                chat = chat, beforeOrderId = before, limit = PAGE_SIZE, includeBoundary = false
            )) }
            val page = response.messages
            if (page.isEmpty()) break
            val reachesKnown = known.isNotEmpty() && page.any { it.id in known }
            var pageChanged = false
            page.forEach { if (existing.put(it.id, it) != it) pageChanged = true }
            // Resolve reply parents and attachment labels in batches before classifying new entries.
            val parents = page.mapNotNull { it.replyToMessageId?.takeIf(String::isNotBlank) }.distinct()
                .filterNot(existing::containsKey)
            if (parents.isNotEmpty()) {
                try {
                    withContext(io) { repo.getChatMessagesByIds(Command.ChatCommand.GetMessagesByIds(chat, parents)) }
                        .forEach { if (existing.put(it.id, it) != it) pageChanged = true }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { Timber.w(e, "Failed to resolve reply parents") }
            }
            if (resolveAttachments(page)) pageChanged = true
            if (pageChanged) {
                changed = true
                val now = SystemClock.elapsedRealtime()
                if (_state.value.entries.isEmpty() || now - lastHistoryPublish >= 500) {
                    lastHistoryPublish = now
                    publish()
                }
            }
            if (page.size < PAGE_SIZE || reachesKnown) break
            val next = page.minByOrNull { it.order }?.order?.takeIf(String::isNotBlank)
            if (next == null || next == before) throw IllegalStateException("Discussion history cursor did not advance")
            before = next
        }
        completed.add(chat)
        return changed
    }

    private suspend fun resolveAttachments(page: List<Chat.Message>): Boolean {
        val ids = page.flatMap { it.attachmentIds() }.distinct().filterNot(attachmentNames::containsKey)
        if (ids.isEmpty()) return false
        var changed = false
        try {
            val records = withContext(io) { repo.searchObjects(space = space,
                filters = listOf(DVFilter(relation = Relations.ID, condition = DVFilterCondition.IN, value = ids)),
                keys = listOf(Relations.ID, Relations.NAME), limit = ids.size) }
            records.map { ObjectWrapper.Basic(it) }.filter { it.isValid }.forEach {
                if (attachmentNames.put(it.id, it.name.orEmpty()) != it.name.orEmpty()) changed = true
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { Timber.w(e, "Failed to resolve attachment names") }
        return changed
    }

    private fun observe(chat: Id) {
        if (chat in observers) return
        observers[chat] = viewModelScope.launch {
            dependencies.chatEventChannel().observe(chat).collect { events -> applyEvents(chat, events) }
        }
    }

    private fun applyEvents(chat: Id, events: List<Event.Command.Chats>) {
        val entries = messages.getOrPut(chat) { mutableMapOf() }
        events.filter { it.context == chat }.forEach { event ->
            when (event) {
                is Event.Command.Chats.Add -> entries[event.id] = event.message.copy(id = event.id, order = event.order)
                is Event.Command.Chats.Update -> entries[event.id] = event.message.copy(id = event.id,
                    order = event.message.order.ifBlank { entries[event.id]?.order.orEmpty() })
                is Event.Command.Chats.UpdateMessageReadStatus -> event.messages.forEach { id ->
                    entries[id]?.let { entries[id] = it.copy(read = event.isRead) }
                }
                is Event.Command.Chats.UpdateMentionReadStatus -> event.messages.forEach { id ->
                    entries[id]?.let { entries[id] = it.copy(mentionRead = event.isRead) }
                }
                is Event.Command.Chats.Delete -> entries.remove(event.message)
                else -> Unit
            }
        }
        publish()
    }

    private fun publish() {
        val participants = dependencies.participants().get().filter { it.spaceId == space.id }
        val byIdentity = participants.associateBy { it.identity }
        val myIds = participants.filter { it.identity == account }.mapTo(mutableSetOf(account)) { it.id }
        val list = messages.flatMap { (chat, history) ->
            val source = sources[chat] ?: return@flatMap emptyList()
            history.values.map { msg ->
                val parent = history[msg.replyToMessageId]
                val personal = classifyDiscussionMessage(msg, parent, myIds, overrides["$chat:${msg.id}"])
                val name = byIdentity[msg.creator]?.name.orEmpty()
                val authorIcon = byIdentity[msg.creator]?.iconImage?.takeIf { it.isNotBlank() }
                    ?.let { ObjectIcon.Profile.Image(dependencies.urlBuilder().thumbnail(it), name) }
                    ?: ObjectIcon.Profile.Avatar(name)
                DiscussionsEntry(source, msg, name, authorIcon, personal.mine, personal.incoming,
                    unread = personal.unread, text = msg.plainText(),
                    quoted = parent?.plainText()?.takeIf(String::isNotBlank),
                    attachmentNames = msg.attachmentIds().map { attachmentNames[it].orEmpty() })
            }
        }.sortedWith(compareByDescending<DiscussionsEntry> { it.message.createdAt }.thenByDescending { it.message.order })
        _state.value = _state.value.copy(entries = list)
        if (account.isNotBlank()) SpaceDiscussionsCount.set(account, space.id, _state.value.unreadCount)
    }

    fun tab(value: DiscussionsTab) { _state.value = _state.value.copy(tab = value, expanded = emptySet()) }
    fun toggleSearch() { _state.value = _state.value.copy(searching = !_state.value.searching, query = "") }
    fun query(value: String) { _state.value = _state.value.copy(query = value) }
    fun filter(unreadOnly: Boolean) {
        prefs.edit().putBoolean(scopeKey + "unread", unreadOnly).apply()
        _state.value = _state.value.copy(unreadOnly = unreadOnly, expanded = emptySet())
    }
    fun expand(chat: Id) {
        val expanded = _state.value.expanded
        _state.value = _state.value.copy(expanded = if (chat in expanded) expanded - chat else expanded + chat)
    }
    fun mark(entry: DiscussionsEntry, read: Boolean = true) {
        if (!entry.incoming || account.isBlank()) return
        overrides[entry.key] = read
        saveRead()
        publish()
    }
    fun markAll() {
        if (_state.value.loading || _state.value.failed || account.isBlank()) return
        _state.value.entries.filter { it.incoming }.forEach { overrides[it.key] = true }
        saveRead()
        publish()
    }
    private fun saveRead() { prefs.edit().putStringSet(scopeKey + "read", overrides.map { (key, read) ->
        (if (read) "1" else "0") + key }.toSet()).apply() }
    fun reply(entry: DiscussionsEntry) {
        if (!_state.value.sending) _state.value = _state.value.copy(replyKey = entry.key, draft = "", sendFailed = false)
    }
    fun draft(text: String) { _state.value = _state.value.copy(draft = text.replace("\n", " ")) }
    fun cancelReply() {
        if (!_state.value.sending) _state.value = _state.value.copy(replyKey = null, draft = "", sendFailed = false)
    }
    fun send() {
        val current = _state.value
        val entry = current.entries.firstOrNull { it.key == current.replyKey } ?: return
        val text = current.draft.trim()
        if (!current.canReply || current.sending || text.isEmpty()) return
        _state.value = current.copy(sending = true, sendFailed = false)
        viewModelScope.launch {
            try {
                val message = if (entry.source.discussion) Chat.Message.newWithBlocks(text, replyToMessageId = entry.message.id, marks = emptyList())
                else Chat.Message.new(text, replyToMessageId = entry.message.id, marks = emptyList())
                val (id, events) = withContext(io) { repo.addChatMessage(Command.ChatCommand.AddMessage(entry.source.chat, message)) }
                applyEvents(entry.source.chat, events)
                // The backend can return an id before a subscription event arrives.
                // Delivery is confirmed. Clear the draft before trying optional readback:
                // a readback failure must never allow resending an already delivered message.
                _state.value = _state.value.copy(sending = false, replyKey = null, draft = "")
                mark(entry)
                if (messages[entry.source.chat]?.containsKey(id) != true) {
                    try {
                        val sent = withContext(io) { repo.getChatMessagesByIds(Command.ChatCommand.GetMessagesByIds(entry.source.chat, listOf(id))) }
                        sent.forEach { messages.getOrPut(entry.source.chat) { mutableMapOf() }[it.id] = it }
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { Timber.w(e, "Reply delivered but could not read back") }
                }
                publish()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                Timber.w(e, "Failed to send discussions reply")
                _state.value = _state.value.copy(sending = false, sendFailed = true)
            }
        }
    }

    private fun Chat.Message.plainText(): String = content?.text?.takeIf(String::isNotBlank)
        ?: blocks.filterIsInstance<Chat.Message.MessageBlock.Text>().joinToString(" ") { it.text }
    private fun Chat.Message.attachmentIds(): List<Id> = attachments.map { it.target } +
        blocks.filterIsInstance<Chat.Message.MessageBlock.Link>().map { it.targetObjectId }

    companion object {
        private const val PAGE_SIZE = 100
        private val OBJECT_KEYS = listOf(Relations.ID, Relations.NAME, Relations.LAYOUT, Relations.LEGACY_LAYOUT,
            Relations.DISCUSSION_ID, Relations.ICON_OPTION, Relations.ICON_EMOJI, Relations.ICON_IMAGE,
            Relations.SPACE_ID, Relations.IS_ARCHIVED, Relations.IS_DELETED, Relations.DONE, Relations.TYPE)
    }
}
