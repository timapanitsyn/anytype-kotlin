package com.anytypeio.anytype.planning

fun distinctLinkIds(values: List<String>): List<String> = values.filter(String::isNotBlank).distinct()

fun laneMembership(values: List<String>, emptyId: String): List<String> =
    distinctLinkIds(values).ifEmpty { listOf(emptyId) }

enum class LinkAction { MOVE, ADD, REMOVE }

fun changeLinks(
    values: List<String>,
    source: String,
    target: String,
    action: LinkAction,
    maxCount: Int = 0,
): List<String>? {
    if (source.isEmpty()) {
        if (values.isNotEmpty()) return null
    } else if (source !in values) {
        return null
    }
    if (action == LinkAction.REMOVE) {
        return if (source.isEmpty()) null else values.filterNot { it == source }
    }
    if (source == target) return values
    if (action == LinkAction.ADD && (source.isEmpty() || target.isEmpty())) return null

    val removed = if (action == LinkAction.MOVE) setOf(source) else emptySet()
    val next = updateGroupLinks(values, removed, listOfNotNull(target.takeIf { it.isNotEmpty() }))
    if (target.isEmpty() && next.isNotEmpty()) return null
    return if (maxCount != 0 && next.size > maxCount) null else next
}

fun changeAxisLinks(
    values: List<String>,
    source: String,
    target: String,
    action: LinkAction,
    multiple: Boolean,
    maxCount: Int = 0,
): List<String>? {
    val canAdd = multiple && source.isNotEmpty() && target.isNotEmpty() && maxCount != 1
    return changeLinks(values, source, target, if (canAdd) action else LinkAction.MOVE, maxCount)
}

// Some board subscriptions group the full set of tags instead of one link at a time.
fun moveGroupLinks(values: List<String>, source: List<String>, target: List<String>): List<String> =
    updateGroupLinks(values, source.toSet(), target).distinct()

private fun updateGroupLinks(values: List<String>, removed: Set<String>, target: List<String>): List<String> = buildList {
    values.filterNotTo(this) { it in removed }
    target.forEach { if (it !in this) add(it) }
}
