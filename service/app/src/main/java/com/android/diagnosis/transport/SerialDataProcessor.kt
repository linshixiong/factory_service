package com.android.diagnosis.transport

import android.util.Log
import com.hoho.android.usbserial.util.HexDump


class SerialDataProcessor(
) {
    companion object {
        private const val TAG = "SerialDataHandler"

        // 协议常量
        private const val STX: Byte = 0x02
        private const val ETX: Byte = 0x03
        private const val DLE: Byte = 0x10
    }


    // 接收状态机
    private enum class ReceiveState {
        WAITING_FOR_STX,
        IN_MESSAGE,
        WAITING_FOR_LRC
    }

    private var receiveState = ReceiveState.WAITING_FOR_STX
    private val receiveBuffer = mutableListOf<Byte>()

    private var serialDataProcessListener: ISerialDataProcessListener? = null

    private var dleReceived = false

    fun setSerialDataProcessListener(listener: ISerialDataProcessListener) {
        serialDataProcessListener = listener
    }

    fun process(data: ByteArray) {
        if (data.isNotEmpty()) {
            val hex = HexDump.dumpHexString(data)

            //handle maintenance mode commands
            try {
                for (byte in data) {
                    processReceivedByte(byte)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing received data", e)
            }
        }
    }

    /**
     * 处理接收到的单个字节（状态机实现）
     */
    private fun processReceivedByte(byte: Byte) {
        when (receiveState) {
            ReceiveState.WAITING_FOR_STX -> {
                if (byte == STX) {
                    receiveState = ReceiveState.IN_MESSAGE
                    receiveBuffer.clear()
                    dleReceived = false
                }
            }

            ReceiveState.IN_MESSAGE -> {
                when {
                    dleReceived -> {
                        // DLE转义：将下一个字节作为原始数据
                        receiveBuffer.add(byte)
                        dleReceived = false
                    }

                    byte == DLE -> {
                        // 遇到DLE，标记转义状态
                        dleReceived = true
                    }

                    byte == ETX -> {
                        // 消息结束，等待LRC
                        receiveState = ReceiveState.WAITING_FOR_LRC
                    }

                    else -> {
                        // 普通数据字节
                        receiveBuffer.add(byte)
                    }
                }
            }

            ReceiveState.WAITING_FOR_LRC -> {

                val jsonMessage = String(receiveBuffer.toByteArray(), Charsets.UTF_8)

                serialDataProcessListener?.onJsonRpcString(jsonMessage)

                // 重置状态机
                receiveState = ReceiveState.WAITING_FOR_STX
                receiveBuffer.clear()
            }
        }
    }


    /**
     * 发送响应到串口
     */
    fun createResponse(response: String): ByteArray? {
        try {
            val responseBytes = response.toByteArray(Charsets.UTF_8)
            val stuffedData = stuffData(responseBytes)
            val lrc = calculateLrc(responseBytes)

            // 构建完整的数据帧：STX + 转义后的数据 + ETX + LRC
            val frame = byteArrayOf(STX) + stuffedData + byteArrayOf(ETX, lrc)


            Log.d(TAG, "createResponse: $response")

            return frame

        } catch (e: Exception) {
            Log.e(TAG, "Error create response", e)
            return null
        }
    }

    /**
     * 数据转义（发送时使用）
     * 对STX、ETX、DLE字节前插入DLE
     */
    private fun stuffData(data: ByteArray): ByteArray {
        val stuffed = mutableListOf<Byte>()

        for (byte in data) {
            when (byte) {
                STX, ETX, DLE -> {
                    stuffed.add(DLE)
                    stuffed.add(byte)
                }

                else -> {
                    stuffed.add(byte)
                }
            }
        }

        return stuffed.toByteArray()
    }

    /**
     * 计算LRC校验和
     * LRC = 数据异或和 异或 ETX
     */
    private fun calculateLrc(data: ByteArray): Byte {
        var lrc: Byte = 0

        // 对数据进行异或
        for (byte in data) {
            lrc = (lrc.toInt() xor byte.toInt()).toByte()
        }

        // 再与ETX异或
        lrc = (lrc.toInt() xor ETX.toInt()).toByte()

        return lrc
    }

}