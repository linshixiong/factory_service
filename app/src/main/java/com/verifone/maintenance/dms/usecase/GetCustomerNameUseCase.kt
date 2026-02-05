package com.verifone.maintenance.dms.usecase

import com.verifone.dmsagent.api.VfiDmsApi

class GetCustomerNameUseCase(private val api: VfiDmsApi) {
    suspend fun execute(): Result<String> =
        try {
            val customerName = api.dmsGetCustomerName()
            Result.success(customerName)
        } catch (e: Exception) {
            Result.failure(e)
        }
}
