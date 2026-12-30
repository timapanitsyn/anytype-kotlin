package com.anytypeio.anytype.middleware.mappers

import com.anytypeio.anytype.core_models.GroupOrder
import com.anytypeio.anytype.core_models.ViewGroup
import kotlin.test.assertEquals
import org.junit.Test

class ToCoreModelMappersTest {

    @Test
    fun `group order round trip preserves indices and hidden column metadata`() {
        val order = GroupOrder(
            viewId = "board",
            viewGroups = listOf(
                ViewGroup("ready", index = 0, isHidden = false, backgroundColor = "green"),
                ViewGroup("archived", index = 1, isHidden = true, backgroundColor = "gray"),
                ViewGroup("pending", index = 2, isHidden = false, backgroundColor = "")
            )
        )

        assertEquals(order, order.toMiddlewareModel().toCoreModelsGroupOrder())
    }

    @Test
    fun `should convert middleware relation type models to core models`() {
        MRelationFormat.values().forEach { mwModel ->
            val coreModel = mwModel.format()
            assertEquals(
                expected = coreModel.code, actual = mwModel.value
            )
        }
    }

    @Test
    fun `should convert middleware object restrictions type models to core models`() {
        MObjectRestriction.values().forEach { mwModel ->
            val coreModel = mwModel.toCoreModel()
            assertEquals(
                expected = coreModel.code, actual = mwModel.value
            )
        }
    }
}
