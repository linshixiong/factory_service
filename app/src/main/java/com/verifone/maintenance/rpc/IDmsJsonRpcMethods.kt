package com.verifone.maintenance.rpc

import com.googlecode.jsonrpc4j.JsonRpcParam
import com.verifone.maintenance.model.GeneralResponse

/**
 * DMS JSON-RPC Methods Interface
 *
 * Defines all DMS-related JSON-RPC methods.
 * These methods are implemented in DmsJsonRpcMethods.kt using Kotlin.
 */
interface IDmsJsonRpcMethods {

    /**
     * Get device serial number from DMS
     * @return Serial number string or error message
     */
    fun dms_GetSerial(): GeneralResponse

    /**
     * Get DMS registration status
     * @return Registration status string or error message
     */
    fun dms_GetRegistrationStatus(): GeneralResponse

    /**
     * Get DMS configuration with optional parameters
     * @param preUrl Pre-configured URL (optional)
     * @param customerUid Customer UID (optional)
     * @param force Force configuration retrieval
     * @return GeneralResponse with success status and message
     */
    fun dms_GetConfig(
        @JsonRpcParam("force") preUrl: String? = null,
        @JsonRpcParam("force") customerUid: String? = null,
        @JsonRpcParam("force") force: Boolean = false
    ): GeneralResponse

    /**
     * Set device ID in DMS
     * @param deviceId Device ID to set (must not be empty)
     * @return GeneralResponse with success status and message
     */
    fun dms_SetDeviceId(@JsonRpcParam("deviceId")  deviceId: String): GeneralResponse

    /**
     * Get device ID from DMS
     * @return Device ID string or error message
     */
    fun dms_GetDeviceId(): GeneralResponse

    /**
     * Run DMS diagnostics
     * @return Diagnostics result string or error message
     */
    fun dms_RunDiagnostics(): GeneralResponse

    /**
     * Reset DMS system
     * @return GeneralResponse with success status and message
     */
    fun dms_Reset(@JsonRpcParam("force") force: Boolean): GeneralResponse

    /**
     * Force DMS to reconnect
     * @return GeneralResponse with success status and message
     */
    fun dms_ForceReconnect(): GeneralResponse

    /**
     * Check DMS health status
     * @return Health check result string or error message
     */
    fun dms_HealthCheck(): GeneralResponse

    /**
     * Register device with DMS
     * @return GeneralResponse with success status and message
     */
    fun dms_Register(@JsonRpcParam("force") force: Boolean): GeneralResponse
}
