package com.anytypeio.anytype.domain.`object`

import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.Payload
import com.anytypeio.anytype.core_models.Struct
import com.anytypeio.anytype.domain.base.BaseUseCase
import com.anytypeio.anytype.domain.block.repo.BlockRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// TODO rename to SetObjectDetails
class UpdateDetail(private val repo: BlockRepository): BaseUseCase<Payload, UpdateDetail.Params>() {

    override suspend fun run(params: Params) = safe {
        repo.setObjectDetail(
            ctx = params.target,
            key = params.key,
            value = params.value
        )
    }

    suspend fun update(target: Id, details: Struct) = withContext(Dispatchers.IO) {
        safe { repo.setObjectDetails(ctx = target, details = details) }
    }

    data class Params(
        val target: Id,
        val key: String,
        val value: Any?
    )
}