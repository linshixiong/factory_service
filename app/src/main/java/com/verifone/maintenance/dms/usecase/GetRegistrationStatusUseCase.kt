package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.Status
import com.verifone.dmsagent.api.VfiDmsApi

class GetRegistrationStatusUseCase(private val api: VfiDmsApi) {
    suspend fun dmsGetRegistrationStatus(): Result<String> {
        return try {

            val status: Status = api.dmsGetRegistrationStatus()
            //val status: Status = Status(true, 0, "Success", "")
            if (status.isSuccess) {
                Result.success("Success (code=${status.code})")
            } else {
                Result.failure(Exception("${status.message ?: ""} (code=${status.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

}
