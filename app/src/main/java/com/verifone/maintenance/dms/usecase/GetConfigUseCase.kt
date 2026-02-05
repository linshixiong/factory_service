package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class GetConfigUseCase(private val api: VfiDmsApi) {
    suspend fun execute(preUrl: String, customerUid: String, forceGetConfig: Boolean): Result<Boolean> =
        try {
            val result = api.dmsGetConfig(preUrl, customerUid, forceGetConfig)
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
