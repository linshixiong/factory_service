package com.verifone.maintenance.rpc

import android.util.Log
import com.googlecode.jsonrpc4j.JsonRpcParam
import com.verifone.dmsagent.api.VfiDmsApi
import com.verifone.maintenance.dms.usecase.*
import com.verifone.maintenance.model.GeneralResponse
import kotlinx.coroutines.runBlocking

/**
 * DMS JSON-RPC Methods Implementation in Kotlin
 *
 * Note: Methods are NOT suspend functions to work properly with Java reflection.
 * UseCase calls are wrapped in runBlocking for synchronous execution.
 */
class DmsJsonRpcMethods(private val vfiDmsApi: VfiDmsApi) : IDmsJsonRpcMethods {

    companion object {
        private const val TAG = "DmsJsonRpcMethods"
    }

    /**
     * Get device serial number from DMS
     * @return Serial number string or error message
     */
    override fun dms_GetSerial(): GeneralResponse {
        return try {
            val useCase = GetSerialNumUseCase(vfiDmsApi)
            val result = runBlocking { useCase.execute() }
            result.fold(
                onSuccess = { serialNumber ->
                    Log.d(TAG, "✓ Serial: $serialNumber")
                    GeneralResponse(true, serialNumber)
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ Error getting serial: ${error.message}")
                    GeneralResponse(false, "Error: ${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception getting serial", e)
            GeneralResponse(false, "Error: ${e.message}")
        }
    }

    /**
     * Get DMS registration status
     * @return Registration status string or error message
     */
    override fun dms_GetRegistrationStatus(): GeneralResponse {
        return try {
            val useCase = GetRegistrationStatusUseCase(vfiDmsApi)
            val result = runBlocking { useCase.dmsGetRegistrationStatus() }
            result.fold(
                onSuccess = { status ->
                    Log.d(TAG, "✓ Status: $status")
                    GeneralResponse(true, status)
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ Error getting status: ${error.message}")
                    GeneralResponse(false, "${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception getting status", e)
            GeneralResponse(false, "Error: ${e.message}")
        }
    }

    /**
     * Get DMS configuration with optional parameters
     * @param preUrl Pre-configured URL (optional)
     * @param customerUid Customer UID (optional)
     * @param force Force configuration retrieval
     * @return GeneralResponse with success status and message
     */
    override fun dms_GetConfig(
        preUrl: String?,
        customerUid: String?,
        force: Boolean
    ): GeneralResponse {
        val url = preUrl.orEmpty()
        val uid = customerUid.orEmpty()

        return try {
            val useCase = GetConfigUseCase(vfiDmsApi)
            val result = runBlocking {
                useCase.execute(url, uid, force)
            }
            result.fold(
                onSuccess = { success ->
                    Log.d(TAG, "✓ Config retrieved with url=$url, uid=$uid")
                    GeneralResponse(
                        success,
                        if (success) "Config retrieved successfully" else "Config retrieved failed"
                    )
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ Config retrieved failed: ${error.message}")
                    GeneralResponse(false, "Error: ${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception getting config", e)
            GeneralResponse(false, "Error: ${e.message}")
        }
    }

    /**
     * Set device ID in DMS
     * @param deviceId Device ID to set (must not be empty)
     * @return GeneralResponse with success status and message
     */
    override fun dms_SetDeviceId(deviceId: String): GeneralResponse {
        if (deviceId.isEmpty()) {
            return GeneralResponse(false, "Device ID cannot be empty")
        }

        return try {
            val useCase = SetDeviceIdUseCase(vfiDmsApi)
            val result = runBlocking {
                useCase.execute(deviceId)
            }
            result.fold(
                onSuccess = { message ->
                    Log.d(TAG, "✓ Device ID set to: $deviceId")
                    GeneralResponse(true, message)
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ Failed to set device ID: ${error.message}")
                    GeneralResponse(false, "${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception setting device ID", e)
            GeneralResponse(false, "Error: ${e.message}")
        }
    }

    /**
     * Get device ID from DMS
     * @return Device ID string or error message
     */
    override fun dms_GetDeviceId(): GeneralResponse {
        return try {
            val useCase = GetDeviceIdUseCase(vfiDmsApi)
            val result = runBlocking { useCase.execute() }
            result.fold(
                onSuccess = { deviceId ->
                    Log.d(TAG, "✓ Device ID: $deviceId")
                    GeneralResponse(true, deviceId)
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ Error getting device ID: ${error.message}")
                    GeneralResponse(true, "Error: ${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception getting device ID", e)
            GeneralResponse(true, "Error: ${e.message}")
        }
    }

    /**
     * Run DMS diagnostics
     * @return Diagnostics result string or error message
     */
    override fun dms_RunDiagnostics(): GeneralResponse {
        return try {
            val useCase = GetDiagnosticsInfoUseCase(vfiDmsApi)
            val result = runBlocking { useCase.execute() }
            result.fold(
                onSuccess = { diagnostics ->
                    Log.d(TAG, "✓ Diagnostics retrieved")
                    GeneralResponse(true, diagnostics)
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ Error getting diagnostics: ${error.message}")
                    GeneralResponse(true, "Error: ${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception getting diagnostics", e)
            GeneralResponse(
                false, "Error: ${e.message}"
            )
        }
    }

    /**
     * Reset DMS system
     * @return GeneralResponse with success status and message
     */
    override fun dms_Reset(force: Boolean): GeneralResponse {
        return try {
            val useCase = ResetUseCase(vfiDmsApi)
            val result = runBlocking { useCase.execute(false) }
            result.fold(
                onSuccess = {
                    Log.d(TAG, "✓ DMS reset successfully")
                    GeneralResponse(true, "DMS reset successfully")
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ DMS reset failed: ${error.message}")
                    GeneralResponse(false, "Error: ${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception resetting DMS", e)
            GeneralResponse(false, "Error: ${e.message}")
        }
    }

    /**
     * Force DMS to reconnect
     * @return GeneralResponse with success status and message
     */
    override fun dms_ForceReconnect(): GeneralResponse {
        return try {
            val useCase = ForceMqttReconnectUseCase(vfiDmsApi)
            val result = runBlocking { useCase.execute() }
            result.fold(
                onSuccess = {
                    Log.d(TAG, "✓ DMS reconnect successfully")
                    GeneralResponse(true, "DMS reconnect successfully")
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ DMS reconnect failed: ${error.message}")
                    GeneralResponse(false, "Error: ${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception reconnect", e)
            GeneralResponse(false, "Error: ${e.message}")
        }
    }

    /**
     * Check DMS health status
     * @return Health check result string or error message
     */
    override fun dms_HealthCheck(): GeneralResponse {
        return try {
            val useCase = HealthCheckUseCase(vfiDmsApi)
            val result = runBlocking { useCase.execute() }
            result.fold(
                onSuccess = { healthStatus ->
                    Log.d(TAG, "✓ Health check: $healthStatus")
                    GeneralResponse(true, healthStatus)
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ Health check failed: ${error.message}")
                    GeneralResponse(false, "Error: ${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception checking health", e)
            "Error: ${e.message}"
            GeneralResponse(false, "Error: ${e.message}")
        }
    }

    /**
     * Register device with DMS
     * @return GeneralResponse with success status and message
     */
    override fun dms_Register(@JsonRpcParam("force") force: Boolean): GeneralResponse {
        return try {
            val useCase = RetryRegistrationUseCase(vfiDmsApi)
            val result = runBlocking { useCase.execute(force) }
            result.fold(
                onSuccess = {
                    Log.d(TAG, "✓ Registration initiated")
                    GeneralResponse(true, "DMS register successfully")
                },
                onFailure = { error ->
                    Log.e(TAG, "✗ Registration failed: ${error.message}")
                    GeneralResponse(false, "Error: ${error.message}")
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception registering device", e)
            GeneralResponse(false, "Error: ${e.message}")
        }
    }

}
