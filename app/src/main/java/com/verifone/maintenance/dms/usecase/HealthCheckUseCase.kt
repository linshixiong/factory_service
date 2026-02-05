package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class HealthCheckUseCase(private val api: VfiDmsApi) {
    suspend fun execute(): Result<String> =
        try {
            val result = api.dmsHealthCheck()
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
