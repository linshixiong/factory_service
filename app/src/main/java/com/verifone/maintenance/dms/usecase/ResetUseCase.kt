package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class ResetUseCase(private val api: VfiDmsApi) {
    suspend fun execute(clearPersistConfig: Boolean): Result<Boolean> =
        try {
            api.dmsReset(clearPersistConfig)
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
