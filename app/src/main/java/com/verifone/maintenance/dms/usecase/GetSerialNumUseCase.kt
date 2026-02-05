package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class GetSerialNumUseCase(private val api: VfiDmsApi) {
    suspend fun execute(): Result<String> =
        try {
            val serialNumber = api.dmsGetSerialNum()
            
            Result.success(serialNumber)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
