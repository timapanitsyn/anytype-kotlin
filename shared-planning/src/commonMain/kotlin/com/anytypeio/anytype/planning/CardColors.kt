package com.anytypeio.anytype.planning

private val cardColors = setOf("grey", "yellow", "orange", "red", "pink", "purple", "blue", "ice", "teal", "lime")

fun firstCardColor(colors: Iterable<String>): String? = colors.firstOrNull { it in cardColors }
