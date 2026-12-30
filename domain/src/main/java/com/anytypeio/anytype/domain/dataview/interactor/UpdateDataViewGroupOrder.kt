package com.anytypeio.anytype.domain.dataview.interactor

import com.anytypeio.anytype.core_models.GroupOrder
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.Payload
import com.anytypeio.anytype.domain.base.AppCoroutineDispatchers
import com.anytypeio.anytype.domain.base.ResultInteractor
import com.anytypeio.anytype.domain.block.repo.BlockRepository

class UpdateDataViewGroupOrder(
    private val repo: BlockRepository,
    dispatchers: AppCoroutineDispatchers
) : ResultInteractor<UpdateDataViewGroupOrder.Params, Payload>(dispatchers.io) {

    override suspend fun doWork(params: Params): Payload = repo.updateDataViewGroupOrder(
        ctx = params.ctx,
        dv = params.dv,
        groupOrder = params.groupOrder
    )

    data class Params(val ctx: Id, val dv: Id, val groupOrder: GroupOrder)
}
