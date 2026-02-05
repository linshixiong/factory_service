package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class RetryRegistrationUseCase(private val api: VfiDmsApi) {
    suspend fun execute(forceRegistration: Boolean): Result<Boolean> =
        try {
            api.dmsRetryRegistration(forceRegistration)
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
