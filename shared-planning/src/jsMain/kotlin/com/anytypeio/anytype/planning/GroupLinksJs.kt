@file:OptIn(ExperimentalJsExport::class)

package com.anytypeio.anytype.planning

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.js.JsName

@JsExport
@JsName("laneMembership")
fun laneMembershipForJs(values: Array<String>, emptyId: String): Array<String> =
    laneMembership(values.asList(), emptyId).toTypedArray()

@JsExport
external interface RecordGroupJs {
    var valueId: String
    var sourceIndices: Array<Int>
}

@JsExport
@JsName("planRecordGroups")
fun planRecordGroupsForJs(valuesByRecord: Array<Array<String>>): Array<RecordGroupJs> =
    planRecordGroups(valuesByRecord.map { it.asList() }).map { group ->
        js("({})").unsafeCast<RecordGroupJs>().apply {
            valueId = group.valueId
            sourceIndices = group.sourceIndices.toTypedArray()
        }
    }.toTypedArray()

@JsExport
@JsName("firstCardColor")
fun firstCardColorForJs(colors: Array<String>): String? = firstCardColor(colors.asList())

@JsExport
@JsName("changeLinks")
fun changeLinksForJs(
    values: Array<String>,
    source: String,
    target: String,
    action: String,
    maxCount: Int = 0,
): Array<String>? = changeLinks(values.asList(), source, target, linkAction(action), maxCount)?.toTypedArray()

@JsExport
@JsName("changeAxisLinks")
fun changeAxisLinksForJs(
    values: Array<String>,
    source: String,
    target: String,
    action: String,
    multiple: Boolean,
    maxCount: Int = 0,
): Array<String>? = changeAxisLinks(values.asList(), source, target, linkAction(action), multiple, maxCount)?.toTypedArray()

private fun linkAction(action: String): LinkAction = when (action) {
    "move" -> LinkAction.MOVE
    "add" -> LinkAction.ADD
    "remove" -> LinkAction.REMOVE
    else -> throw IllegalArgumentException("Invalid link action: $action")
}
