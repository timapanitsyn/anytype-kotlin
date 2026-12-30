package com.anytypeio.anytype.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardColorsTest {
    @Test
    fun usesTheFirstSupportedOptionColorInRecordOrder() {
        assertEquals("grey", firstCardColor(listOf("default", "", "grey", "red")))
        assertEquals("teal", firstCardColor(listOf("teal", "grey")))
        assertNull(firstCardColor(listOf("default", "black")))
    }
}
