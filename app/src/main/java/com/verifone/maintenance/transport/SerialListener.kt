package com.verifone.maintenance.transport

import android.util.Log
import com.verifone.maintenance.factory.FactoryCommandHandler
import com.verifone.maintenance.rpc.JsonRpcServerManager
import com.verifone.maintenance.utils.Utils
import tp.xmaihh.serialport.SerialHelper
import tp.xmaihh.serialport.bean.ComBean
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Serial port listener implementation with STX/ETX/LRC/DLE protocol support
 *
 * Core functionality:
 * 1. Listen to serial port data stream
 * 2. Implement STX/ETX/LRC/DLE protocol handling (byte stuffing)
 * 3. Parse JSON-RPC requests and forward to RPC server
 * 4. Encapsulate responses with protocol framing and send back
 *
 * Protocol format: STX + (escaped data) + ETX + LRC
 * - STX: 0x02 (Start of frame)
 * - ETX: 0x03 (End of frame)
 * - DLE: 0x10 (Data Link Escape - byte stuffing)
 * - LRC: XOR checksum (Longitudinal Redundancy Check)
 *
 * Thread-safe implementation with proper resource management
 */
class SerialListener(
    private val context: android.content.Context,
    private val rpcServer: JsonRpcServerManager
) {

    companion object {
        private const val TAG = "SerialListener"

        // Protocol constants
        private const val STX: Byte = 0x02
        private const val ETX: Byte = 0x03
        private const val DLE: Byte = 0x10

        // Serial port configuration
        private const val SERIAL_PORT_PATH = "/dev/ttyHS1"
        private const val BAUD_RATE = 115200

        // Buffer size limits (prevent memory issues)
        private const val MAX_RECEIVE_BUFFER_SIZE = 8192  // 8KB max message size
        private const val MAX_FRAME_BUFFER_SIZE = 16384   // 16KB max frame size

        // Timeout configuration
        private const val READ_TIMEOUT = 1000
        private const val WRITE_TIMEOUT = 1000
        private const val RECONNECT_DELAY = 1000L

        // Maintenance mode command marker
        private const val MAINTENANCE_MODE_MARKER: Byte = 0x02
    }

    // Thread-safe serial port instance
    @Volatile
    private var mSerialHelper: SerialHelper? = null

    // Thread safety
    private val isRunning = AtomicBoolean(false)
    private val serialLock = ReentrantLock()
    private val stateLock = ReentrantLock()

    // Receive state machine
    private enum class ReceiveState {
        WAITING_FOR_STX,    // Waiting for frame start
        IN_MESSAGE,         // Receiving message data
        WAITING_FOR_LRC     // Waiting for checksum byte
    }

    @Volatile
    private var receiveState = ReceiveState.WAITING_FOR_STX

    // Buffers with thread-safe access
    private val receiveBuffer = mutableListOf<Byte>()  // Unescaped data
    private val frameBuffer = mutableListOf<Byte>()    // Complete frame for LRC calculation

    @Volatile
    private var dleReceived = false

    /**
     * Start serial port listener with proper resource initialization
     * @return true if started successfully, false otherwise
     */
    fun start(): Boolean {
        if (isRunning.get()) {
            Log.w(TAG, "Serial listener is already running")
            return true
        }

        return serialLock.withLock {
            try {
                if (openSerialPort()) {
                    isRunning.set(true)
                    Log.i(
                        TAG,
                        "Serial listener started successfully on $SERIAL_PORT_PATH @ $BAUD_RATE baud"
                    )
                    true
                } else {
                    Log.e(TAG, "Failed to open serial port $SERIAL_PORT_PATH")
                    false
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error starting serial listener", e)
                false
            }
        }
    }

    /**
     * Stop serial port listener and cleanup resources
     */
    fun stop() {
        if (!isRunning.compareAndSet(true, false)) {
            Log.d(TAG, "Serial listener is not running")
            return
        }

        serialLock.withLock {
            try {
                mSerialHelper?.close()
                mSerialHelper = null

                // Clear buffers
                stateLock.withLock {
                    receiveBuffer.clear()
                    frameBuffer.clear()
                    receiveState = ReceiveState.WAITING_FOR_STX
                    dleReceived = false
                }

                Log.i(TAG, "Serial listener stopped and resources cleaned up")
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping serial listener", e)
            }
        }
    }

    /**
     * Open serial port with proper error handling
     * @return true if port opened successfully, false otherwise
     */
    private fun openSerialPort(): Boolean {
        Log.d(TAG, "Opening serial port: $SERIAL_PORT_PATH")

        try {
            mSerialHelper = object : SerialHelper(SERIAL_PORT_PATH, BAUD_RATE) {
                override fun onDataReceived(comBean: ComBean) {
                    val bytes = comBean.bRec
                    if (bytes.isNotEmpty()) {
                        Log.d(TAG, "Received serial data: ${Utils.encodeHexString(bytes)}")
                        onNewData(bytes)
                    }
                }
            }
            //mSerialHelper?.flowCon = 1
            mSerialHelper?.apply {
                open()
            }

            Log.i(TAG, "Serial port opened successfully")
            return true
        } catch (ex: Exception) {
            Log.e(TAG, "Error opening serial port $SERIAL_PORT_PATH", ex)
            mSerialHelper = null
            return false
        }
    }

    /**
     * Serial data receive callback with command routing
     * Routes data to maintenance mode or factory test handler
     */
    fun onNewData(data: ByteArray) {
        if (data.isEmpty()) {
            Log.w(TAG, "Received empty data array")
            return
        }

        try {
            // Route based on first byte marker
            if (data[0] == MAINTENANCE_MODE_MARKER) {
                // Handle maintenance mode commands (STX/ETX/LRC protocol)
                processMaintenanceModeData(data)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing received data", e)
        }
    }

    /**
     * Process maintenance mode data through state machine
     */
    private fun processMaintenanceModeData(data: ByteArray) {
        stateLock.withLock {
            try {
                for (byte in data) {
                    processReceivedByte(byte)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in maintenance mode data processing", e)
                resetReceiveState()
            }
        }
    }

    /**
     * Serial port error callback with auto-reconnect
     */
    fun onRunError(e: Exception) {
        Log.e(TAG, "Serial port run error", e)

        // Attempt reconnection if still supposed to be running
        if (isRunning.get()) {
            Log.i(TAG, "Attempting to reconnect serial port...")
            stop()
            Thread.sleep(RECONNECT_DELAY)
            start()
        }
    }

    /**
     * Process received byte through state machine
     * Implements STX/ETX/DLE protocol with buffer overflow protection
     */
    private fun processReceivedByte(byte: Byte) {
        // Buffer overflow protection
        if (receiveBuffer.size >= MAX_RECEIVE_BUFFER_SIZE) {
            Log.e(TAG, "Receive buffer overflow, resetting state machine")
            resetReceiveState()
            return
        }

        if (frameBuffer.size >= MAX_FRAME_BUFFER_SIZE) {
            Log.e(TAG, "Frame buffer overflow, resetting state machine")
            resetReceiveState()
            return
        }

        when (receiveState) {
            ReceiveState.WAITING_FOR_STX -> {
                if (byte == STX) {
                    receiveState = ReceiveState.IN_MESSAGE
                    receiveBuffer.clear()
                    frameBuffer.clear()
                    frameBuffer.add(STX)
                    dleReceived = false
                    Log.v(TAG, "STX received, entering message state")
                }
            }

            ReceiveState.IN_MESSAGE -> {
                when {
                    dleReceived -> {
                        // DLE escape: subtract 0x10 from next byte
                        val unescapedByte = (byte.toInt() - 0x10).toByte()
                        receiveBuffer.add(unescapedByte)
                        frameBuffer.add(byte)  // Keep escaped byte in frame
                        dleReceived = false
                        Log.v(
                            TAG,
                            "DLE escape processed: 0x${
                                String.format(
                                    "%02X",
                                    byte
                                )
                            } -> 0x${String.format("%02X", unescapedByte)}"
                        )
                    }

                    byte == DLE -> {
                        // Mark escape state
                        frameBuffer.add(byte)
                        dleReceived = true
                        Log.v(TAG, "DLE received, expecting escaped byte")
                    }

                    byte == ETX -> {
                        // End of message, wait for LRC
                        frameBuffer.add(ETX)
                        receiveState = ReceiveState.WAITING_FOR_LRC
                        Log.v(TAG, "ETX received, waiting for LRC")
                    }

                    else -> {
                        // Normal data byte
                        receiveBuffer.add(byte)
                        frameBuffer.add(byte)
                    }
                }
            }

            ReceiveState.WAITING_FOR_LRC -> {
                // Calculate LRC: XOR all bytes from index 1 (skip STX) to end (include ETX)
                val calculatedLrc = calculateReceivedLrc()

                if (byte == calculatedLrc) {
                    // LRC verification passed
                    val jsonMessage = String(receiveBuffer.toByteArray(), Charsets.UTF_8)
                    Log.d(
                        TAG,
                        "✓ LRC verified, processing message (${receiveBuffer.size} bytes): $jsonMessage"
                    )
                    processJsonRpcRequest(jsonMessage)
                } else {
                    Log.w(
                        TAG,
                        "✗ LRC mismatch: received=0x${
                            String.format(
                                "%02X",
                                byte
                            )
                        }, calculated=0x${String.format("%02X", calculatedLrc)}"
                    )
                    Log.d(
                        TAG,
                        "Frame: ${frameBuffer.size} bytes, Data: ${receiveBuffer.size} bytes"
                    )

                    // Fallback: attempt to process valid JSON despite LRC error
                    attemptJsonRecovery()
                }

                // Reset state machine for next frame
                resetReceiveState()
            }
        }
    }

    /**
     * Calculate LRC for received frame
     * @return XOR checksum of frame data (excluding STX, including ETX)
     */
    private fun calculateReceivedLrc(): Byte {
        var lrc: Byte = 0
        // XOR from index 1 (skip STX) to end (include ETX)
        for (i in 1 until frameBuffer.size) {
            lrc = (lrc.toInt() xor frameBuffer[i].toInt()).toByte()
        }
        return lrc
    }

    /**
     * Attempt to recover and process JSON data when LRC check fails
     */
    private fun attemptJsonRecovery() {
        try {
            val jsonMessage = String(receiveBuffer.toByteArray(), Charsets.UTF_8).trim()
            if (jsonMessage.startsWith("{") && jsonMessage.endsWith("}")) {
                Log.w(TAG, "Data appears to be valid JSON, processing despite LRC mismatch")
                processJsonRpcRequest(jsonMessage)
            } else {
                Log.e(TAG, "Data is not valid JSON format, rejecting")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to recover data despite LRC mismatch", e)
        }
    }

    /**
     * Reset receive state machine to initial state
     */
    private fun resetReceiveState() {
        receiveState = ReceiveState.WAITING_FOR_STX
        receiveBuffer.clear()
        frameBuffer.clear()
        dleReceived = false
    }

    /**
     * Process JSON-RPC request and send response
     * Handles request validation, processing, and error responses
     */
    private fun processJsonRpcRequest(jsonRequest: String) {
        if (jsonRequest.isBlank()) {
            Log.w(TAG, "Received empty JSON-RPC request")
            return
        }
        try {
            Log.d(TAG, "Processing JSON-RPC request: $jsonRequest")
            Thread {
                // Forward request to RPC server for processing
                val response = rpcServer.processRequest(jsonRequest)

                if (response.isNotEmpty()) {
                    // Send response back through serial port
                    sendResponse(response)
                    Log.d(TAG, "Response sent successfully")
                } else {
                    Log.w(TAG, "RPC server returned empty response")
                }
            }.start()
        } catch (e: Exception) {
            Log.e(TAG, "Error processing JSON-RPC request: $jsonRequest", e)

            // Send JSON-RPC error response
            val errorResponse = buildJsonRpcError(-32603, "Internal error: ${e.message}")
            sendResponse(errorResponse)
        }
    }

    /**
     * Build JSON-RPC error response
     * @param code Error code (standard JSON-RPC error codes)
     * @param message Error message
     * @return JSON-RPC error response string
     */
    private fun buildJsonRpcError(code: Int, message: String): String {
        return """{"jsonrpc":"2.0","error":{"code":$code,"message":"$message"},"id":null}"""
    }

    /**
     * Send raw byte array response to serial port
     * Thread-safe with proper null checking
     */
    private fun sendResponse(data: ByteArray) {
        if (data.isEmpty()) {
            Log.w(TAG, "Attempted to send empty byte array")
            return
        }

        serialLock.withLock {
            try {
                val helper = mSerialHelper
                if (helper?.isOpen == true) {
                    helper.send(data)
                    Log.d(TAG, "Sent ${data.size} bytes to serial: ${Utils.encodeHexString(data)}")
                } else {
                    Log.w(TAG, "Cannot send data: serial port is not open")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error sending ${data.size} bytes to serial", e)
            }
        }
    }

    /**
     * Send string response to serial port with protocol framing
     * Applies STX/ETX/LRC/DLE protocol encoding
     * @param response Response string to send
     */
    private fun sendResponse(response: String) {
        if (response.isBlank()) {
            Log.w(TAG, "Attempted to send empty response")
            return
        }

        serialLock.withLock {
            try {
                // Convert string to bytes
                val responseBytes = response.toByteArray(Charsets.UTF_8)

                // Apply byte stuffing (escape STX, ETX, DLE)
                val stuffedData = stuffData(responseBytes)

                // Calculate LRC checksum
                val lrc = calculateLrc(responseBytes)

                // Build complete frame: STX + stuffed_data + ETX + LRC
                val frame = byteArrayOf(STX) + stuffedData + byteArrayOf(ETX, lrc)

                // Send through serial port
                val helper = mSerialHelper
                if (helper?.isOpen == true) {
                    helper.send(frame)
                    Log.d(
                        TAG,
                        "Sent ${frame.size} bytes frame to serial: ${Utils.encodeHexString(frame)}"
                    )
                    Log.d(TAG, "Response content: $response")
                } else {
                    Log.w(TAG, "Cannot send response: serial port is not open")
                }

            } catch (e: Exception) {
                Log.e(TAG, "Error sending response: $response", e)
            }
        }
    }

    /**
     * Apply byte stuffing for transmission
     * Escapes STX, ETX, DLE bytes using DLE + (byte + 0x10) encoding
     * @param data Original data bytes
     * @return Escaped data bytes
     */
    private fun stuffData(data: ByteArray): ByteArray {
        val stuffed = mutableListOf<Byte>()
        var escapedCount = 0

        for (byte in data) {
            when (byte) {
                STX, ETX, DLE -> {
                    // Escape special bytes: DLE + (byte + 0x10)
                    stuffed.add(DLE)
                    stuffed.add((byte.toInt() + 0x10).toByte())
                    escapedCount++
                }

                else -> {
                    stuffed.add(byte)
                }
            }
        }

        if (escapedCount > 0) {
            Log.v(
                TAG,
                "Byte stuffing: ${data.size} bytes -> ${stuffed.size} bytes (escaped $escapedCount bytes)"
            )
        }

        return stuffed.toByteArray()
    }

    /**
     * Calculate LRC checksum for transmission
     * LRC = XOR of (stuffed_data + ETX), excluding STX
     * @param data Original data bytes (before stuffing)
     * @return LRC checksum byte
     */
    private fun calculateLrc(data: ByteArray): Byte {
        var lrc: Byte = 0

        // XOR stuffed data bytes
        val stuffedData = stuffData(data)
        for (byte in stuffedData) {
            lrc = (lrc.toInt() xor byte.toInt()).toByte()
        }

        // XOR with ETX
        lrc = (lrc.toInt() xor ETX.toInt()).toByte()

        Log.v(TAG, "Calculated LRC: 0x${String.format("%02X", lrc)}")
        return lrc
    }

    /**
     * Get current serial port status and diagnostics
     * @return Map containing status information
     */
    fun getStatus(): Map<String, Any> {
        return serialLock.withLock {
            stateLock.withLock {
                mapOf(
                    "running" to isRunning.get(),
                    "portOpen" to (mSerialHelper?.isOpen ?: false),
                    "portPath" to SERIAL_PORT_PATH,
                    "baudRate" to BAUD_RATE,
                    "receiveState" to receiveState.name,
                    "receiveBufferSize" to receiveBuffer.size,
                    "frameBufferSize" to frameBuffer.size,
                    "dleReceived" to dleReceived
                )
            }
        }
    }

    /**
     * Check if serial port is currently open and running
     * @return true if port is open and listener is running
     */
    fun isActive(): Boolean = isRunning.get() && (mSerialHelper?.isOpen ?: false)

    /**
     * Get human-readable status string
     * @return Status description
     */
    fun getStatusString(): String {
        val status = getStatus()
        return buildString {
            append("SerialListener Status:\n")
            append("  Running: ${status["running"]}\n")
            append("  Port Open: ${status["portOpen"]}\n")
            append("  Port: ${status["portPath"]} @ ${status["baudRate"]} baud\n")
            append("  State: ${status["receiveState"]}\n")
            append("  Buffers: RX=${status["receiveBufferSize"]}, Frame=${status["frameBufferSize"]}")
        }
    }
}