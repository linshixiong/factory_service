package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class ForceMqttReconnectUseCase(private val api: VfiDmsApi) {
    suspend fun execute(): Result<Boolean> =
        try {
            api.dmsForceMqttReconnect()
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
