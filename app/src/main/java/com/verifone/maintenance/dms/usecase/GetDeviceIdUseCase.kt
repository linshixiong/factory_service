package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class GetDeviceIdUseCase(private val api: VfiDmsApi) {
    suspend fun execute(): Result<String> =
        try {
            val deviceId = api.dmsGetDeviceId()
            Result.success(deviceId)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
