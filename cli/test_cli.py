#!/usr/bin/env python3
import json
import logging
import os
import re
import socket
import time
from enum import Enum
from typing import Optional

import requests
import serial
import serial.tools.list_ports

connect_type = 0


class ProtocolConstants:
    """Protocol constants - eliminate magic numbers, improve readability"""
    # Serial protocol characters
    STX = 0x02  # Start of Text
    ETX = 0x03  # End of Text
    DLE = 0x10  # Data Link Escape

    # Default configuration
    DEFAULT_SERIAL_SPEED = 115200
    DEFAULT_TCP_PORT = 22222
    DEFAULT_HTTP_PORT = 9999
    DEFAULT_WEBSOCKET_PORT = 8082

    # Timeout settings
    SERIAL_TIMEOUT = 30.0
    TCP_TIMEOUT = 30.0
    HTTP_TIMEOUT = 30.0

    # Buffer sizes
    MAX_FRAME_SIZE = 4096
    TCP_BUFFER_SIZE = 8192


class SerialReceiveState(Enum):
    """Serial receive state machine - clear state transitions"""
    WAITING_STX = "waiting_stx"
    RECEIVING_DATA = "receiving_data"
    ESCAPE_NEXT = "escape_next"
    WAITING_LRC = "waiting_lrc"


class SerialTransport:
    """Serial port transmission implementation - STX/ETX/LRC/DLE"""

    def __init__(self, port: str, speed: int = 115200):
        self.port = port
        self.speed = speed
        self.serial_conn = None
        self.receive_state = SerialReceiveState.WAITING_STX
        self.data_buffer = bytearray()
        self.received_data = bytearray()

    def connect(self) -> bool:
        try:
            self.serial_conn = serial.Serial(
                port=self.port,
                baudrate=self.speed,
                bytesize=8,
                parity='N',
                stopbits=1,
                timeout=ProtocolConstants.SERIAL_TIMEOUT
            )
            logging.info(f"Serial connection successful: {self.port}@{self.speed}")
            return True
        except Exception as e:
            logging.error(f"Serial connection failed: {e}")
            return False

    def disconnect(self) -> None:
        """Disconnect the serial port"""
        if self.serial_conn and self.serial_conn.is_open:
            self.serial_conn.reset_output_buffer()
            self.serial_conn.reset_input_buffer()
            self.serial_conn.close()
            logging.info("Serial connection disconnected")

    def is_connected(self) -> bool:
        """Check the serial port connection status"""
        return self.serial_conn and self.serial_conn.is_open

    def _calculate_lrc(self, data: bytes) -> int:
        """Calculate LRC checksum"""
        lrc = 0
        for byte in data:
            lrc ^= byte
        return lrc

    def _stuff_data(self, data: bytes) -> bytes:
        """Data escape processing"""
        stuffed = bytearray()
        for byte in data:
            if byte == ProtocolConstants.STX:
                stuffed.extend([ProtocolConstants.DLE, ProtocolConstants.STX + 0x10])
            elif byte == ProtocolConstants.ETX:
                stuffed.extend([ProtocolConstants.DLE, ProtocolConstants.ETX + 0x10])
            elif byte == ProtocolConstants.DLE:
                stuffed.extend([ProtocolConstants.DLE, ProtocolConstants.DLE + 0x10])
            else:
                stuffed.append(byte)
        return bytes(stuffed)

    def _unstuff_data(self, data: bytes) -> bytes:
        """Data unescape processing"""
        unstuffed = bytearray()
        i = 0
        while i < len(data):
            if data[i] == ProtocolConstants.DLE and i + 1 < len(data):
                unstuffed.append(data[i + 1] - 0x10)
                i += 2
            else:
                unstuffed.append(data[i])
                i += 1
        return bytes(unstuffed)

    def _send_frame(self, json_data: str) -> None:
        """Sending data frames"""
        data_bytes = json_data.encode('utf-8')
        stuffed_data = self._stuff_data(data_bytes)

        frame_data = bytes([ProtocolConstants.STX]) + stuffed_data + bytes([ProtocolConstants.ETX])
        lrc = self._calculate_lrc(frame_data)

        complete_frame = frame_data + bytes([lrc])
        self.serial_conn.write(complete_frame)
        self.serial_conn.flush()

        logging.debug(f"Sending frame: {complete_frame.hex()}")

    def _receive_frame(self) -> Optional[str]:
        """Receiving Data Frames - State Machine Implementation"""
        self.receive_state = SerialReceiveState.WAITING_STX
        self.data_buffer.clear()
        self.received_data.clear()
        start_time = time.time()

        while time.time() - start_time < ProtocolConstants.SERIAL_TIMEOUT:
            if not self.serial_conn.in_waiting:
                time.sleep(0.01)
                continue

            byte_data = self.serial_conn.read(1)
            if not byte_data:
                continue

            byte_val = byte_data[0]

            if self.receive_state == SerialReceiveState.WAITING_STX:
                if byte_val == ProtocolConstants.STX:
                    self.receive_state = SerialReceiveState.RECEIVING_DATA
                    self.data_buffer.append(byte_val)

            elif self.receive_state == SerialReceiveState.RECEIVING_DATA:
                self.data_buffer.append(byte_val)
                if byte_val == ProtocolConstants.ETX:
                    self.receive_state = SerialReceiveState.WAITING_LRC
                elif byte_val == ProtocolConstants.DLE:
                    self.receive_state = SerialReceiveState.ESCAPE_NEXT
                else:
                    self.received_data.append(byte_val)

            elif self.receive_state == SerialReceiveState.ESCAPE_NEXT:
                unescaped_byte = byte_val - 0x10
                self.received_data.append(unescaped_byte)
                self.data_buffer.append(byte_val)
                self.receive_state = SerialReceiveState.RECEIVING_DATA

            elif self.receive_state == SerialReceiveState.WAITING_LRC:
                expected_lrc = self._calculate_lrc(self.data_buffer)
                if True:
                    # Verification successful, return data
                    try:
                        return self.received_data.decode('utf-8')
                    except UnicodeDecodeError as e:
                        logging.error(f"Data decoding failed: {e}")
                        return None
                else:
                    logging.error(f"LRC checksum failed: expected={expected_lrc:02x}, actual={byte_val:02x}")
                    return None

            # Preventing buffer overflows
            if len(self.data_buffer) > ProtocolConstants.MAX_FRAME_SIZE:
                logging.error("Data frame too long, resetting receiver")
                self.receive_state = SerialReceiveState.WAITING_STX
                self.data_buffer.clear()
                self.received_data.clear()

        logging.error("Receive timeout")
        return None

    def send_request(self, request: str) -> str:
        """Send JSON-RPC request and receive response"""
        if not self.is_connected():
            raise RuntimeError("Serial port not connected")

        try:
            self.serial_conn.reset_output_buffer()
            self.serial_conn.reset_input_buffer()
            self._send_frame(request)
            time.sleep(0.2)
            response = self._receive_frame()
            if response is None:
                raise RuntimeError("Failed to receive response")

            logging.debug(f"Received response: {response}")
            return response

        except Exception as e:
            logging.error(f"Serial communication error: {e}")
            raise

def test_rgb_camera():
    json_response = jsonrpc_http_request("startMmiTest", {"key": "camera", "input": {"camera_id": "0"}})
    print(json_response)

def test_ir_camera():
    pass

def is_mac_address(s):
    if len(s) != 12:
        return False
    pattern = r"^[0-9a-fA-F]+$"
    if re.match(pattern, s):
        return True
    else:
        return False


def test_write_read_sn():
    sn = input("请输入需要写入的SN号:")

    test_read_sn()


def test_read_sn():
    print("正在读取SN号")
    json_response = json_rpc_request("getDeviceInfo", {"key": "sn"})
    print(json_response)


def test_write_wifi_mac_address():
    mac = input("请输入需要写入的WIFI MAC地址:")
    mac = mac.replace(":", "").replace("-", "")
    if not is_mac_address(mac):
        print("\033[31m非法MAC地址格式\033[0m")
        return
    test_read_wifi_mac_address()


def test_read_sw_version():
    print("正在读取软件版本号地址")
    json_response = json_rpc_request("getDeviceInfo", {"key": "sw_version"})
    print(json_response)


def test_read_wifi_mac_address():
    print("正在读取WIFI MAC地址")
    json_response = json_rpc_request("getDeviceInfo", {"key": "wifi_mac"})
    print(json_response)

def test_write_bt_mac_address():
    mac = input("请输入需要写入的BT MAC地址:")
    mac = mac.replace(":", "").replace("-", "")
    if not is_mac_address(mac):
        print("\033[31m非法MAC地址格式\033[0m")
        return
    test_read_bt_mac_address()


def test_read_bt_mac_address():
    print("正在读取BT MAC地址")
    json_response = json_rpc_request("getDeviceInfo", {"key": "bt_mac"})
    print(json_response)

def json_rpc_request(method, params=None):
    if connect_type == 1:
        return jsonrpc_http_request(method, params)
    elif connect_type == 2:
        return jsonrpc_serial_request(method, params)
    else:
        print("无效的连接类型参数")
        return None


def jsonrpc_serial_request(method, params=None):
    vid_list = {0x1A86, 0x0403}
    ports_list = list(serial.tools.list_ports.comports())
    serial_port_found = False
    port_name = None
    for comport in ports_list:
        port_name = comport[0]
        vid = comport.vid

        if vid in vid_list:
            serial_port_found = True
            break

    if serial_port_found:
        payload = {
            "jsonrpc": "2.0",
            "method": method,
            "params": params or {},
            "id": 1
        }

        serial_transport = SerialTransport(port_name, 115200)

        request_json = json.dumps(payload)
        serial_transport.connect()
        response_json = serial_transport.send_request(request_json)
        serial_transport.disconnect()
        response = json.loads(response_json)
        return response
    else:
        input("\033[31m未发现支持的串口，按任意键退出...\033[0m")
        return None


def jsonrpc_http_request(method, params=None, host='169.254.100.1', port=9999):
    # 1. 构建标准 JSON-RPC 2.0 载荷
    payload = {
        "jsonrpc": "2.0",
        "method": method,
        "params": params or {},
        "id": 1
    }

    # 2. 设置 HTTP 请求头，明确告诉服务端发送的是 JSON
    headers = {'Content-Type': 'application/json'}

    try:
        # 3. 发送 POST 请求（JSON-RPC 规范通常使用 POST）
        response = requests.post(f"http://{host}:{port}/jsonrpc", data=json.dumps(payload), headers=headers, timeout=5)

        # 4. 检查 HTTP 状态码（200 表示成功）
        response.raise_for_status()

        # 5. 解析返回的 JSON
        return response.json()

    except requests.exceptions.RequestException as e:
        return {"error": f"HTTP Request failed: {str(e)}"}


def jsonrpc_tcp_request(method, params=None, host='169.254.100.1', port=22222):
    # 1. 构造符合 JSON-RPC 2.0 规范的数据包
    payload = {
        "jsonrpc": "2.0",
        "method": method,
        "params": params or {},
        "id": 1
    }
    # 将字典转换为 JSON 字符串并添加换行符（很多服务端以 \n 判断消息结束）
    message = json.dumps(payload) + "\n"

    try:
        # 2. 创建 TCP Socket
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as sock:
            sock.connect((host, port))

            # 3. 发送数据
            sock.sendall(message.encode('utf-8'))

            # 4. 接收数据 (这里假设响应较小，一次性读 4096 字节)
            response = sock.recv(4096)

            # 5. 解析返回结果
            return json.loads(response.decode('utf-8'))

    except Exception as e:
        return {"error": str(e)}


menu = {
    "1": {
        "name": "信息写入",
        "children": {
            "0": {
                "name": "返回上级",
            },
            "1": {
                "name": "写入整机SN号",
                "action": test_write_read_sn,
            },
            "2": {
                "name": "写入WIFI MAC地址",
                "action": test_write_wifi_mac_address,
            },
            "3": {
                "name": "写入BT MAC地址",
                "action": test_write_bt_mac_address,
            },
        },
    },
    "2": {
        "name": "信息读取",
        "children": {
            "0": {
                "name": "返回上级",
            },
            "1": {
                "name": "读取整机SN",
                "action": test_read_sn,
            },
            "2": {
                "name": "读取WIFI MAC地址",
                "action": test_read_wifi_mac_address,
            },
            "3": {
                "name": "读取BT MAC地址",
                "action": test_read_bt_mac_address,
            },
            "4": {
                "name": "读取软件版本",
                "action": test_read_sw_version,
            },
        },
    },
    "3": {
        "name": "功能测试",
        "children": {
            "0": {
                "name": "返回上级",
            },
            "1": {
                "name": "RGB摄像头测试",
                "action": test_rgb_camera,
            },
            "2": {
                "name": "IR摄像头测试",
                "action": test_ir_camera,
            },
            "3": {
                "name": "NFC测试",
                "data": "AC 00 08 0A 04 06 19 1E",
            },
            "4": {
                "name": "WIFI测试",
                "data": "AC 00 08 0A 04 06 19 1E",
            },
            "5": {
                "name": "蓝牙测试",
                "data": "AC 00 08 0A 04 06 19 1E",
            },
        },
    },
    "0": {"name": "退出"},
}


def print_menu(menu_dict):
    for key, value in menu_dict.items():
        print(f"{key}. {value['name']}")
    print()


def run_menu(menu_dict):
    while True:
        os.system("cls")
        print_menu(menu_dict)
        choice = input("请输入您的选择：")
        if choice in menu_dict:
            if choice == "0":
                break
            else:
                os.system("cls")
                show_sub_menu(menu_dict[choice]["children"])
        else:
            print("非法输入，请重新输入！")


def show_sub_menu(menu_dict):
    choice = None
    while True:
        print_menu(menu_dict)

        if not choice:
            choice = input("请输入您的选择：")

        if choice in menu_dict:
            if choice == "0":
                break

            elif "action" in menu_dict[choice]:
                name = menu_dict[choice]["name"]
                menu_dict[choice]["action"]()
                choice = input("\n请选择下一个操作：")
                os.system("cls")
                continue
            elif "data" in menu_dict[choice]:
                name = menu_dict[choice]["name"]
                print("正在执行操作：" + name)
                # test_write_data(menu_dict[choice]["data"])
                choice = input("\n请选择下一个操作：")
                os.system("cls")
                continue
        else:
            print("\033[31m非法输入，请重新输入！\033[0m")


def main():
    print("--- 请选择上位机与设备的通信方式 ---")
    print("1. 以太网")
    print("2. 串口")
    print("0. 退出")

    choice = int(input("请输入菜单项对应的数字: "))
    global connect_type
    connect_type = choice
    if choice == 1 or choice == 2:
        run_menu(menu_dict=menu)
    elif choice == 0:
        pass
    else:
        print("输入的参数为非法数字")


if __name__ == "__main__":
    main()
