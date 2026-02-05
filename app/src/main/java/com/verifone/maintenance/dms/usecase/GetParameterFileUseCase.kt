package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class GetParameterFileUseCase(private val api: VfiDmsApi) {
    suspend fun execute(applicationName: String): Result<Boolean> =
        try {
            api.dmsGetParameterFile(applicationName)
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
