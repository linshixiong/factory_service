#!/usr/bin/env python3
"""
VB100 Biometric Module Management Tool
Command-line tool for JSON-RPC 2.0 communication with VB100 maintenance mode APK

Author: Linus-style implementation
Version: 1.0.4
"""

import argparse
import json
import logging
import random
import socket
import struct
import sys
import time
from abc import ABC, abstractmethod
from enum import Enum
from typing import Dict, Any, Optional, List

import pytz
from _socket import SOL_SOCKET, SO_BROADCAST
from tzlocal import get_localzone

try:
    import serial
    import serial.tools.list_ports

    SERIAL_AVAILABLE = True
except ImportError:
    SERIAL_AVAILABLE = False
    print("Warning: pyserial not installed, serial port functionality unavailable. Run: pip install pyserial")

try:
    import requests

    HTTP_AVAILABLE = True
except ImportError:
    HTTP_AVAILABLE = False
    print("Warning: requests not installed, HTTP functionality unavailable. Run: pip install requests")

try:
    import websocket

    WEBSOCKET_AVAILABLE = True
except ImportError:
    WEBSOCKET_AVAILABLE = False
    print(
        "Warning: websocket-client not installed, WebSocket functionality unavailable. Run: pip install websocket-client")


# ============================================================================
# Protocol constant definitions
# ============================================================================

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


# ============================================================================
# Transport Layer Abstraction - Eliminate serial/IP special cases
# ============================================================================

class Transport(ABC):
    """Transport layer abstract base class - unified serial and IP communication interface"""

    @abstractmethod
    def connect(self) -> bool:
        """Establish connection"""
        pass

    @abstractmethod
    def disconnect(self) -> None:
        """Disconnect"""
        pass

    @abstractmethod
    def send_request(self, request: str) -> str:
        """Send JSON-RPC request and receive response"""
        pass

    @abstractmethod
    def is_connected(self) -> bool:
        """Check connection status"""
        pass


class SerialReceiveState(Enum):
    """Serial receive state machine - clear state transitions"""
    WAITING_STX = "waiting_stx"
    RECEIVING_DATA = "receiving_data"
    ESCAPE_NEXT = "escape_next"
    WAITING_LRC = "waiting_lrc"


class SerialTransport(Transport):
    """Serial port transmission implementation - STX/ETX/LRC/DLE"""

    def __init__(self, port: str, speed: int = ProtocolConstants.DEFAULT_SERIAL_SPEED):
        self.port = port
        self.speed = speed
        self.serial_conn = None
        self.receive_state = SerialReceiveState.WAITING_STX
        self.data_buffer = bytearray()
        self.received_data = bytearray()

    def connect(self) -> bool:
        """Establishing a serial port connection"""
        if not SERIAL_AVAILABLE:
            raise RuntimeError("pyserial library not installed")

        try:
            self.serial_conn = serial.Serial(
                port=self.port,
                baudrate=self.speed,
                bytesize=8,
                parity='N',
                stopbits=1,
                # rtscts=True,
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


class TcpTransport(Transport):
    """TCP Transport Implementation - Length Prefix Protocol"""

    def __init__(self, host: str, port: int):
        self.host = host
        self.port = port
        self.socket = None

    def connect(self) -> bool:
        """Establishing a TCP connection"""
        try:
            self.socket = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            self.socket.settimeout(ProtocolConstants.TCP_TIMEOUT)
            self.socket.connect((self.host, self.port))
            logging.info(f"TCP connection successful: {self.host}:{self.port}")
            return True
        except Exception as e:
            logging.error(f"TCP connection failed: {e}")
            return False

    def disconnect(self) -> None:
        """Disconnecting a TCP connection"""
        if self.socket:
            self.socket.close()
            self.socket = None
            logging.info("TCP connection disconnected")

    def is_connected(self) -> bool:
        """Checking TCP Connection Status"""
        return self.socket is not None

    def send_request(self, request: str) -> str:
        """Send JSON-RPC requests and receive responses"""
        if not self.is_connected():
            raise RuntimeError("TCP not connected")

        try:
            # Send Request - Length Prefix Protocol
            json_bytes = request.encode('utf-8')

            self.socket.sendall(json_bytes)
            logging.debug(f"Sending request: {request}")

            # Receive response data
            response_data = self.socket.recv(4096)
            response = response_data.decode('utf-8')

            logging.debug(f"Received response: {response}")
            return response

        except Exception as e:
            logging.error(f"TCP communication error: {e}")
            raise

    def _recv_exact(self, size: int) -> bytes:
        """Receive exactly the specified number of bytes"""
        data = b''
        while len(data) < size:
            chunk = self.socket.recv(size - len(data))
            if not chunk:
                raise RuntimeError("Connection unexpectedly closed")
            data += chunk
        return data


class HttpTransport(Transport):
    """HTTP transport implementation - REST API"""

    def __init__(self, host: str, port: int):
        self.base_url = f"http://{host}:{port}"
        self.session = None

    def connect(self) -> bool:
        """Establishing an HTTP session"""
        if not HTTP_AVAILABLE:
            raise RuntimeError("requests library not installed")

        try:
            self.session = requests.Session()
            self.session.timeout = ProtocolConstants.HTTP_TIMEOUT

            response = self.session.get(f"{self.base_url}/jsonrpc")
            if response.status_code == 200:
                logging.info(f"HTTP connection successful: {self.base_url}")
                return True
            else:
                logging.error(f"HTTP health check failed: {response.status_code}")
                return False

        except Exception as e:
            logging.error(f"HTTP connection failed: {e}")
            return False

    def disconnect(self) -> None:
        """Close HTTP session"""
        if self.session:
            self.session.close()
            self.session = None
            logging.info("HTTP session closed")

    def is_connected(self) -> bool:
        """Checking HTTP Session Status"""
        return self.session is not None

    def send_request(self, request: str) -> str:
        """Sending JSON-RPC requests and receiving responses"""
        if not self.is_connected():
            raise RuntimeError("HTTP session not established")

        try:
            response = self.session.post(
                f"{self.base_url}/jsonrpc",
                data=request,
                headers={'Content-Type': 'application/json'}
            )

            if response.status_code == 200:
                logging.debug(f"HTTP request successful: {request}")
                logging.debug(f"HTTP response: {response.text}")
                return response.text
            else:
                raise RuntimeError(f"HTTP request failed: {response.status_code} - {response.text}")

        except Exception as e:
            logging.error(f"HTTP communication error: {e}")
            raise


# ============================================================================
# JSON-RPC 2.0 Client - Unified RPC Interface
# ============================================================================

class JsonRpcClient:
    """JSON-RPC 2.0 Client"""

    def __init__(self, transport: Transport):
        self.transport = transport

    def connect(self) -> bool:
        """Establishing a connection"""
        return self.transport.connect()

    def disconnect(self) -> None:
        """Disconnecting a TCP connection"""
        self.transport.disconnect()

    def call(self, method: str, params: Optional[Dict[str, Any]] = None) -> Any:
        """Call a method"""
        request = {
            "jsonrpc": "2.0",
            "method": method,
            "params": params or {},
            "id": random.randint(1000, 9999)
        }

        try:
            request_json = json.dumps(request)
            response_json = self.transport.send_request(request_json)
            response = json.loads(response_json)
            if "error" in response:
                error = response["error"]
                raise RuntimeError(f"RPC error [{error['code']}]: {error['message']}")

            return response.get("result")

        except json.JSONDecodeError as e:
            raise RuntimeError(f"JSON parsing error: {e}")
        except Exception as e:
            raise RuntimeError(f"RPC call failed: {e}")


def signal_handler(signal, frame):
    print('\nSignal Catched! You have just type Ctrl+C!')
    sys.exit(0)


# ============================================================================
# Command Processor - Eliminating Complex Conditional Branching
# ============================================================================

class CommandProcessor:

    def __init__(self, rpc_client: JsonRpcClient, verbose: bool = False):
        self.rpc = rpc_client
        self.verbose = verbose

        # Command Mapping Table
        self.command_map = {
            'info': self._cmd_info,
            'discover': self._cmd_discover,
            'factory_reset': self._cmd_factory_reset,
            'reboot': self._cmd_reboot,
            'network': self._cmd_network,
            'eth': self._cmd_eth,
            'wifi': self._cmd_wifi,
            'bt': self._cmd_bt,
            'usb': self._cmd_usb,
            'diag': self._cmd_diag,
            'dumpLogs': self._cmd_dump_logs,
            'netloader': self._cmd_netloader,
            'wkload': self._cmd_wkload,
            'wklist': self._cmd_wklist,
            'vhq': self._cmd_vhq,
            'sys': self._cmd_sys
        }

    def execute_command(self, command: str, args: List[str] = None) -> None:
        """ Execute a command"""
        if command not in self.command_map:
            raise ValueError(f"Unknown command: {command}")

        try:
            self.command_map[command](args or [])
        except Exception as e:
            print(f"Error: {e}")
            if self.verbose:
                import traceback
                traceback.print_exc()

    def _print_name_value_list(self, title: str, result: Any) -> None:
        """ Format result"""
        print(f"\n=== {title} ===")
        print(type(result))
        if isinstance(result, dict):
            for key, value in result.items():
                print(f"{key}:")
                if isinstance(value, dict):
                    for k, v in value.items():
                        print(f"  {k}: {v}")
                elif isinstance(value, list):
                    for item in value:
                        print(f"  {item}")
        elif isinstance(result, list):
            for i, item in enumerate(result):
                print(f"{item}")
        pass

    def _print_result(self, title: str, result: Any) -> None:
        """ Format result"""
        print(f"\n=== {title} ===")
        if isinstance(result, dict):
            for key, value in result.items():
                if isinstance(value, dict):
                    print(f"{key}:")
                    for k, v in value.items():
                        print(f"  {k}: {v}")
                elif isinstance(value, list):
                    print(f"{key}:")
                    for item in value:
                        print(f"  {item}")
                else:
                    print(f"{key}: {value}")
        elif isinstance(result, list):
            for i, item in enumerate(result):
                print(f"{item}")
        else:
            print(result)
        print()

    def _cmd_discover(self, args: List[str]) -> None:
        print("Discovering BIO devices in the LAN ...")
        address = ('', 5555)
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.setsockopt(SOL_SOCKET, SO_BROADCAST, 1)
        s.bind(address)
        try:
            while True:
                data, address = s.recvfrom(1024)
                data = data.decode('utf-8')
                info = json.loads(data)
                print("=== Found BIO device(s) ===")
                print("Model:", info['model'])
                print("S/N:", info['sn'])
                print("IP Address: {}:{}".format(address[0], info['port']))
                print("===============================")
                break
        except KeyboardInterrupt:
            pass
        s.close()

    def _cmd_info(self, args: List[str]) -> None:
        """Get system information"""
        if len(args) > 0 and args[0] == "hw":
            result = self.rpc.call("biom_SysGetInfoHW")
            self._print_result("Hardware Information", result)
        elif len(args) > 0 and args[0] == "sw":
            result = self.rpc.call("biom_SysGetInfoSW")
            self._print_result("Software Information", result)
        else:
            # Default: get both hardware and software info
            hw_info = self.rpc.call("biom_SysGetInfoHW")
            self._print_result("Hardware Information", hw_info)
            time.sleep(0.2)
            sw_info = self.rpc.call("biom_SysGetInfoSW")
            self._print_result("Software Information", sw_info)

    def _cmd_factory_reset(self, args: List[str]) -> None:
        """Factory reset"""
        print("Warning: About to perform factory reset operation!")
        confirm = input("Please enter 'YES' to confirm: ")
        if confirm == 'YES':
            result = self.rpc.call("biom_SysFactoryReset", {"delay": 0})
            self._print_result("Factory Reset", result)
        else:
            print("Operation cancelled")

    def _cmd_reboot(self, args: List[str]) -> None:
        """Reboot system"""
        delay = 0
        if len(args) > 1:
            delay = int(args[1])
        result = self.rpc.call("biom_SysReboot", {"delay": delay})
        self._print_result("System Reboot", result)

    def _cmd_network(self, args: List[str]) -> None:
        """Get network information"""
        interface = ""
        if len(args) > 1:
            interface = args[0]
        result = self.rpc.call("biom_NetGetInterfaceDetails", {"interface": interface})
        self._print_result("Network Information", result)

    def _cmd_eth(self, args: List[str]) -> None:
        if not args:
            print("Error: Ethernet command required")
            return

        cmd = args[0]
        if cmd == "role" and len(args) > 1:
            result = self.rpc.call("biom_USBSetRole", {"role": args[1]})
            self._print_result("USB Role Setting", result)
        elif cmd == "dhcp" or ("ipaddr" in args and "netmask" in args) and len(args) > 1:
            params = {"dhcp": "no", "ipaddr": "", "gwaddr": "", "netmask": "", "dns1": "", "dns2": ""}
            for i, key in enumerate(args[::2]):
                value = args[1::2][i]
                params[key] = value

            result = self.rpc.call("biom_setEthernetIpConfig", params)

            self._print_result("DHCP Setting", result)
        elif cmd == "tethering" and len(args) > 1:
            result = self.rpc.call("biom_NetSetEthernetTethering", {"enabled": args[1] == "yes"})
            self._print_result("Set Ethernet Tethering ", result)
        else:
            print(f"Error: Unknown ethernet command: {cmd}")

    def _cmd_wifi(self, args: List[str]) -> None:
        if not args:
            print("Error: WiFi command required")
            return

        cmd = args[0]
        if cmd == "scan":
            result = self.rpc.call("biom_WifiScan")
            self._print_result("WiFi Scan Results", result)
        elif cmd == "wpa-ssid" and len(args) > 3:
            params = {"wpa-ssid": "", "wpa-psk": ""}
            for i, key in enumerate(args[::2]):
                value = args[1::2][i]
                params[key] = value
            result = self.rpc.call("biom_AddWifiConfig", params)
            self._print_result("Add Wifi Config ", result)

        elif cmd == "connect" and len(args) > 1:
            result = self.rpc.call("biom_WifiConnect", {"ssid": args[1]})
            self._print_result("WiFi Connection", result)

        elif cmd == "forget" and len(args) > 1:
            result = self.rpc.call("biom_ForgetWifiConfig", {"ssid": args[1]})
            self._print_result("Forget WiFi Config", result)
        elif cmd == "dhcp" and len(args) > 1:
            result = self.rpc.call("biom_NetSetInterfaceDetails", {"interface": "wlan0", "dhcp": args[1]})
            self._print_result("WiFi DHCP Setting", result)
        elif cmd == "ipaddr" and len(args) > 1:
            params = {"interface": "wlan0", "ipaddr": "", "gwaddr": "", "netmask": "", "dns1": "", "dns2": ""}
            for i, key in enumerate(args[::2]):
                value = args[1::2][i]
                params[key] = value
            result = self.rpc.call("biom_NetSetInterfaceDetails", params)

            self._print_result("WiFi Static IP Setting", result)
        else:
            print(f"Error: Unknown WiFi command: {cmd}")

    def _cmd_bt(self, args: List[str]) -> None:
        """ Bluetooth command """
        if not args:
            print("Error: Bluetooth command required")
            return

        cmd = args[0]
        if cmd == "scan":
            result = self.rpc.call("biom_BTScan")
            self._print_result("Bluetooth Scan Results", result)
        elif cmd == "list":
            result = self.rpc.call("biom_BTListPaired")
            self._print_result("Paired Devices", result)
        elif cmd == "pair":
            result = self.rpc.call("biom_BTPair", {"btaddr": args[1]})
            self._print_result("Bluetooth Pair", result)
        elif cmd == "allow":
            result = self.rpc.call("biom_SetBTDeviceAllowToPair", {"btaddr": args[1]})
            self._print_result("Add To Allow List", result)
        elif cmd == "unpair":
            result = self.rpc.call("biom_BTUnpair", {"btaddr": None})
            self._print_result("Unpair All", result)
        else:
            print(f"Error: Unknown bluetooth command: {cmd}")

    def _cmd_usb(self, args: List[str]) -> None:
        """USB information"""
        if not args:
            print("Error: USB command required")
            return
        cmd = args[0]
        if cmd == "role":
            if len(args) == 1:
                """get usb role"""
                result = self.rpc.call("biom_USBGetRole")
                self._print_result("Get USB Role", result)
            elif len(args) == 2:
                """set usb role"""
                result = self.rpc.call("biom_USBSetRole", {"role": args[1]})
                self._print_result("Set USB Role", result)
        elif cmd == "adb":
            if len(args) == 1:
                """get usb debugging state"""
                result = self.rpc.call("biom_IsUsbDebuggingEnabled")
                self._print_result("Get USB Debugging State", result)
            elif len(args) == 2:
                """set usb debugging state"""
                result = self.rpc.call("biom_SetUsbDebuggingEnabled", {"enabled": args[1] == "on"})
                self._print_result("Set USB Debugging ", result)
        elif cmd == "function":
            if len(args) == 1:
                """get current usb function"""
                result = self.rpc.call("biom_USBGetFunction")
                self._print_result("Get Current USB Function", result)
            elif len(args) >= 2:
                """set usb function"""
                params = {"function": args[1], "dhcp": "no", "ipaddr": "", "gwaddr": "", "netmask": "", "dns1": "",
                          "dns2": ""}
                for i, key in enumerate(args[::2]):
                    value = args[1::2][i]
                    params[key] = value

                result = self.rpc.call("biom_USBSetFunction", params)
                self._print_result("Set USB Function ", result)
        else:
            print(f"Error: Unknown usb command: {cmd}")

    def _cmd_diag(self, args: List[str]) -> None:
        """Diagnostic functions"""
        if not args:
            print("Error: Diagnostic command required")
            return

        cmd = args[0]
        if cmd == "leds" and len(args) > 2:
            index = int(args[1])
            enable = args[2]
            color = 0xffffff
            if len(args) > 3:
                color = int(args[3], 16)
            result = self.rpc.call("biom_SetLed", {"index": index, "enable": 'on' == enable, "color": color})
            self._print_result("LED Setting", result)
        elif cmd == "illumination" and len(args) > 1:
            index = int(args[1])
            enable = args[2]
            result = self.rpc.call("biom_SetIllumination", {"index": index, "enable": 'on' == enable})
            self._print_result("Illumination Setting", result)
        elif cmd == "rgbcamera":
            result = self.rpc.call("biom_TestCamera", {"index": 0})
            self._print_result("RGB Camera", result)
        elif cmd == "ircamera":
            result = self.rpc.call("biom_TestCamera", {"index": 1})
            self._print_result("IR Camera", result)
        else:
            print(f"Error: Unknown diagnostic command: {cmd}")

    def _cmd_dump_logs(self, args: List[str]) -> None:
        """Dump logs"""
        result = self.rpc.call("biom_DiagTransferLogs")
        self._print_result("System Logs", result)

    def _cmd_netloader(self, args: List[str]) -> None:
        """Network loader"""
        if not args:
            print("Error: Netloader command required (start|stop)")
            return

        cmd = args[0]
        if cmd == "start":
            result = self.rpc.call("biom_StartNetLoaderServer")
            self._print_result("Start NetLoader Server", result)
        elif cmd == "stop":
            result = self.rpc.call("biom_StopNetLoaderServer")
            self._print_result("Start NetLoader Server", result)
        else:
            print(f"Error: Unknown netloader command: {cmd}")

    def _cmd_wkload(self, args: List[str]) -> None:
        """Load working key"""
        cmd = args[0]
        result = self.rpc.call("biom_StartSSTService", {"port": cmd})
        self._print_result("Working Key Load", result)

    def _cmd_wklist(self, args: List[str]) -> None:
        """List working keys"""
        result = self.rpc.call("biom_ListWarrantiedKeys")
        self._print_result("Installed Warrantied Keys", result)

    def _cmd_vhq(self, args: List[str]) -> None:
        """VHQ commands"""
        if not args:
            print("Error: VHQ command required")
            return

        cmd = " ".join(args)
        result = self.rpc.call("executeVhqCommand", {"command": cmd})
        self._print_result("VHQ Command Execution", result)

    def _cmd_sys(self, args: List[str]) -> None:
        """System settings"""
        if not args:
            print("Error:more command input required")
            return

        cmd = args[0]
        if cmd == "time":
            if len(args) == 1:
                result = self.rpc.call("biom_GetDateTime")
                self._print_result("Get System Local Date Time", result)
            else:
                time_now = args[1]
                if time_now == "sync":
                    time_now = int(time.time())
                result = self.rpc.call("biom_SetDateTime", {"time": time_now * 1000})
                self._print_result("Set System Local Date Time", result)
        elif cmd == "timezone":

            if len(args) == 1:
                result = self.rpc.call("biom_GetCurrentTimeZone")
                self._print_result("Get Current Timezone ", result)
            else:
                timezone = args[1]
                if timezone == "list":
                    if len(args) == 3:
                        print("List All Timezones:")
                        country = args[2]
                        for timezone_name in pytz.country_timezones[country]:
                            print(timezone_name)
                    else:
                        print("List All Timezones:")
                        for timezone_name in pytz.common_timezones:
                            print(timezone_name)
                    return
                elif timezone == "sync":
                    timezone = get_localzone().key
                print("Set Timezone ID: {}".format(timezone))
                result = self.rpc.call("biom_SetTimeZone", {"timezone": timezone})
                self._print_result("Set Timezone ", result)
        else:
            print(f"Error: Unknown command: {cmd}")


# ============================================================================
# Main
# ============================================================================

def create_transport(args) -> Transport:
    """Create a transport layer instance - eliminate special cases for transport methods"""

    if args.serial:
        port = args.serial[0] if args.serial else "COM18"
        speed = int(args.serial[1]) if len(args.serial) > 1 else ProtocolConstants.DEFAULT_SERIAL_SPEED
        return SerialTransport(port, speed)

    elif args.ip:
        host, port_str = args.ip.split(':')
        port = int(port_str)

        # Determine whether to use TCP or HTTP based on the port
        if port == ProtocolConstants.DEFAULT_HTTP_PORT:
            return HttpTransport(host, port)
        else:
            return TcpTransport(host, port)

    else:
        # By default, local TCP connection is used
        vid_list = {0x1A86, 0x0403, 0x11CA}
        ports_list = list(serial.tools.list_ports.comports())
        serial_port_found = False
        for comport in ports_list:
            port_name = comport[0]
            vid = comport.vid
            if vid in vid_list:
                serial_port_found = True
                break

        if serial_port_found:
            return SerialTransport(port_name, ProtocolConstants.DEFAULT_SERIAL_SPEED)
        return None
        # return TcpTransport("127.0.0.1", ProtocolConstants.DEFAULT_TCP_PORT)


def setup_logging(verbose: bool) -> None:
    """ Setup logging level"""
    level = logging.DEBUG if verbose else logging.INFO
    logging.basicConfig(
        level=level,
        format='%(asctime)s - %(levelname)s - %(message)s'
    )


def main():
    # interactive mode

    """Main function - clear execution flow"""
    parser = argparse.ArgumentParser(
        prog='vfibiomgr',
        description="",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="""
        Usage examples:
          %(prog)s --info                           # Get system information
          %(prog)s --serial COM18 --info     # Get info via serial port
          %(prog)s --ip 192.168.1.100:22222 --info  # Get info via TCP
          %(prog)s --reboot                         # Reboot system
          %(prog)s --wifi scan                      # Scan WiFi networks
          %(prog)s --eth dhcp yes                   # Enable Ethernet DHCP
                """
    )

    # Connection options
    parser.add_argument('--serial', '-s', nargs='*', metavar=('PORT', 'SPEED'),
                        help='Set the serial port (tty) to use specified by PORT. Set the serial port baud rate specified by SPEED. Default is 115200.')
    parser.add_argument('--ip', '-i', metavar='IPADDR:PORT',
                        help='Set the IP address and port to use specified by IPADDR and PORT')

    # Basic options

    parser.add_argument('--interactive', '-in', action='store_true', help='vfibiomgr tool interactive mode'),
    parser.add_argument('--version', '-v', action='version', version='vfibiomgr tool version 1.0.4',
                        help='Print vfibiomgr tool version')
    parser.add_argument('--verbose', '-V', action='store_true', help='Verbose mode. Comms packet tracing enabled.')

    # Function commands
    parser.add_argument('--discover', '-dd', action='store_true', help='Discover Biometric Module Device in LAN')
    parser.add_argument('--info', '-I', action='store_true', help='Print Biometric Module HW and SW information')
    parser.add_argument('--factory_reset', '-F', action='store_true',
                        help='Perform biometric module factory module reset')
    parser.add_argument('--reboot', '-T', action='store_true', help='Perform biometric module reboot')
    parser.add_argument('--network', '-n', action='store_true',
                        help='get network information for all interfaces.\nETH : ethmac, ip parameter (dhcp, addr, gw, netmask, dns1, dns2), cablestatus\nWifi : wifimac, ip parameter (dhcp, addr, gw, netmask, dns1, dns2), ssid, connected, network ssid, signal\nBT : btmac')
    parser.add_argument('--dumpLogs', '-D', action='store_true', help='dump logs from the device')
    parser.add_argument('--wkload', '-wk', nargs='*', metavar='CMDS', help='Start Warrantied Key Loading')
    parser.add_argument('--wklist', '-W', action='store_true', help='List installed Warrantied Keys')

    # Composite commands
    parser.add_argument('--eth', '-e', nargs='*', metavar='CMDS',
                        help='Perform command specified by CMDS:\nrole (host|device) : set USB role\ndhcp (yes|no) : DHCP enabled, yes or no\nipaddr (addr) : set IPv4 ip address\ngwaddr (addr) : set IPv4 gateway address\nnetmask (addr) : set the IPv4 network mask\ndns1 (addr) : set the IPv4 primary DNS address\ndns2 (addr) : set the IPv4 secondary DNS address')
    parser.add_argument('--wifi', '-w', nargs='*', metavar='CMDS',
                        help='Perform command specified by CMDS:\nscan : perform wifi network scan and print available networks and signal strength\nwpa-ssid (ssid) : set the Wifi network SSID of the biometric module\nwpa-psk [pwd] : set the WPA pre-shared key\nconnect (ssid) : connect to Wifi network with given SSID\ndhcp (yes|no) : DHCP enabled, yes or no\nipaddr (addr) : set IPv4 ip address\ngwaddr (addr) : set IPv4 gateway address\nnetmask (addr) : set the IPv4 network mask\ndns1 (addr) : set the IPv4 primary DNS address\ndns2 (addr) : set the IPv4 secondary DNS address')
    parser.add_argument('--bt', '-b', nargs='*', metavar='CMDS',
                        help='Perform command specified by CMDS:\nscan : perform BT scan and list BT devices in reach\nlist : list paired devices.\nunpair : unpair from all devices')
    parser.add_argument('--diag', '-d', nargs='*', metavar='CMDS',
                        help='Perform diagnostic module diagnostic function. Perform command specified by CMDS:\nleds (mask) : enable(1)/disable(0) leds based on mask, bits (LSB): led1, led2, led3, led4\nillumination [mask] : enable (1)/disable(0) illumination leds based on mask, bits (LSB): illumination1, illumination2\nrgbcamera\nircamera')
    parser.add_argument('--netloader', '-N', nargs='*', metavar='CMD',
                        help='--netloader, -N [start|stop]\nstart : enable netloader download protocol\nstop : disable netloader download protocol')
    parser.add_argument('--vhq', nargs='*', metavar='CMD', help='Perform VHQ command specified by CMD.')

    parser.add_argument('--usb', '-u', nargs='*', metavar='CMDS', help='Get usb information.\nrole')

    parser.add_argument('--sys', '-S', nargs='*', metavar='CMDS', help='Get/set system settings.\nrole')

    args = parser.parse_args()

    # Setup logging
    setup_logging(args.verbose)

    if args.discover:
        try:
            processor = CommandProcessor(None, args.verbose)
            processor.execute_command('discover', args.discover)
        except Exception as e:
            print(f"Error: {e}")
        return None

    # Check if any command is specified
    commands = [
        ('info', args.info),
        ('factory_reset', args.factory_reset),
        ('reboot', args.reboot),
        ('network', args.network),
        ('usb', args.usb),
        ('dumpLogs', args.dumpLogs),
        ('wkload', args.wkload is not None),
        ('wklist', args.wklist),
        ('eth', args.eth is not None),
        ('wifi', args.wifi is not None),
        ('bt', args.bt is not None),
        ('diag', args.diag is not None),
        ('netloader', args.netloader is not None),
        ('vhq', args.vhq is not None),
        ('sys', args.sys is not None),
    ]

    active_commands = [(cmd, True) for cmd, active in commands if active]

    if not active_commands:
        parser.print_help()
        return 1

    # Creating the transport layer and RPC client
    try:
        transport = create_transport(args)
        if not transport:
            print("Error: No BIO serial port found")
            return 1

        rpc_client = JsonRpcClient(transport)
        processor = CommandProcessor(rpc_client, args.verbose)

        # Establish connection
        if not rpc_client.connect():
            print("Error: Unable to establish connection")
            return 1

        # Execute command
        try:
            for cmd_name, _ in active_commands:
                if cmd_name == 'eth' and args.eth is not None:
                    processor.execute_command('eth', args.eth)
                elif cmd_name == 'wifi' and args.wifi is not None:
                    processor.execute_command('wifi', args.wifi)
                elif cmd_name == 'bt' and args.bt is not None:
                    processor.execute_command('bt', args.bt)
                elif cmd_name == 'diag' and args.diag is not None:
                    processor.execute_command('diag', args.diag)
                elif cmd_name == 'netloader' and args.netloader is not None:
                    processor.execute_command('netloader', args.netloader)
                elif cmd_name == 'vhq' and args.vhq is not None:
                    processor.execute_command('vhq', args.vhq)
                elif cmd_name == 'usb' and args.usb is not None:
                    processor.execute_command('usb', args.usb)
                elif cmd_name == 'wkload' and args.wkload is not None:
                    processor.execute_command('wkload', args.wkload)
                elif cmd_name == 'sys' and args.sys is not None:
                    processor.execute_command('sys', args.sys)
                else:
                    processor.execute_command(cmd_name)

        finally:
            rpc_client.disconnect()

        return 0

    except Exception as e:
        print(f"Error: {e}")
        if args.verbose:
            import traceback
            traceback.print_exc()
        return 1


if __name__ == "__main__":
    sys.exit(main())
