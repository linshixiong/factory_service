package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class GetDiagnosticsInfoUseCase(private val api: VfiDmsApi) {
    suspend fun execute(): Result<String> =
        try {
            val diagnosticInfo = api.dmsGetDiagnosticsInfo()
            var str = "serviceVersion=${diagnosticInfo.serviceVersion}\n"
            str += "serviceLaunchTime=${diagnosticInfo.serviceLaunchTime}\n"
            str += "lastRegistrationCode=${diagnosticInfo.lastRegistrationCode}\n"
            str += "mqttConnected=${diagnosticInfo.mqttConnected}\n"
            Result.success(str)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
