package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.Status
import com.verifone.dmsagent.api.VfiDmsApi

class SetDeviceIdUseCase(private val api: VfiDmsApi) {
    suspend fun execute(deviceId: String): Result<String> =
        try {
            val status: Status = api.dmsSetDeviceId(deviceId)
            if (status.isSuccess) {
                Result.success("Device ID set successfully")
            } else {
                Result.failure(Exception("${status.message}(code=${status.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
}
