import socket
import struct
import sys
import threading
import time
from time import sleep

MCAST_GRP = 'ff02::1111'  # 链路本地范围的组播地址
MCAST_PORT = 12346

sock_sender = None
sock_receiver = None


def start_sender(if_index):
    global sock_sender
    sock_sender = socket.socket(socket.AF_INET6, socket.SOCK_DGRAM)

    # 3. 设置组播发出的接口 (IPV6_MULTICAST_IF)
    # 对于 IPv6，该参数通常是接口索引的二进制表示
    sock_sender.setsockopt(socket.IPPROTO_IPV6, socket.IPV6_MULTICAST_IF, struct.pack('I', if_index))

    print(f"正在通过接口(Index: {if_index}) 发送数据到 [{MCAST_GRP}]:{MCAST_PORT}")

    try:
        for i in range(20):
            message = f"Hello IPv6 Multicast from Python! Time: {time.time()}"
            # 注意：发送到链路本地组播地址时，地址末尾建议加上 %interface_name
            dest_addr = (f"{MCAST_GRP}%{if_index}", MCAST_PORT, 0, if_index)
            # print(dest_addr)
            sock_sender.sendto(message.encode('utf-8'), dest_addr)

            sleep(0.1)

    except IOError as e:
        print("发送停止")
    finally:
        sock_sender.close()


def start_receive_udp_broadcast():
    # 1. 创建 UDP 套接字
    global sock_receiver
    sock_receiver = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)

    # 2. 设置套接字选项，允许接收广播
    # {Link: socket.SO_BROADCAST www.python.org}
    # (需要导入 socket 模块才能使用 SO_BROADCAST)
    sock_receiver.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)

    # 3. 绑定 IP 地址和端口
    # 0.0.0.0 表示监听所有网络接口
    # 选择一个未被占用的端口，例如 9999
    bind_address = ('0.0.0.0', 8888)
    sock_receiver.bind(bind_address)

    print(f"UDP 广播接收器已启动，正在监听 {bind_address}...")

    try:
        while True:
            # 4. 接收数据
            # 缓冲区大小设为 1024 字节
            data, addr = sock_receiver.recvfrom(1024)
            message = data.decode('utf-8')  # 解码接收到的字节数据
            print(f"接收到来自 {addr} 的广播: {message}")
            if sock_sender:
                sock_sender.close()
    except IOError as e:
        print("接收器已停止。")
    finally:
        # 5. 关闭套接字
        sock_receiver.close()


def start_receiver(if_index):
    # 1. 创建 IPv6 UDP 套接字
    sock = socket.socket(socket.AF_INET6, socket.SOCK_DGRAM, socket.IPPROTO_UDP)

    # 2. 允许端口复用（允许多个进程绑定同一端口）
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)

    # 3. 绑定到组播端口
    # 在 IPv6 中，通常绑定到空地址 '::'
    sock.bind(('::', MCAST_PORT))

    # 5. 构造加入组播组的请求 (ipv6_mreq 结构体)
    # 结构: 16字节的组播地址 + 4字节的接口索引
    mreq = socket.inet_pton(socket.AF_INET6, MCAST_GRP) + struct.pack('@I', if_index)

    # 6. 加入组播组
    sock.setsockopt(socket.IPPROTO_IPV6, socket.IPV6_JOIN_GROUP, mreq)

    print(f"正在 (Index: {if_index}) 上监听组播组 [{MCAST_GRP}]:{MCAST_PORT}...")

    try:
        while True:
            data, addr = sock.recvfrom(1024)
            if "android" in data.decode('utf-8'):
                print(f"收到来自 {addr} 的消息: {data.decode('utf-8', errors='ignore')}")
    except KeyboardInterrupt:
        print("\n正在停止接收...")
    finally:
        sock.close()
    pass


def linux_watch_ip_changes():
    if_name = "enx00e04c360001"
    f = open("/sys/class/net/" + if_name + "/ifindex", 'r')
    if_index = f.read()

    start_sender(int(if_index))
    pass


def windows_watch_ip_changes():
    import wmi

    c = wmi.WMI()

    # 创建事件监听器，监听 Win32_NetworkAdapterConfiguration 的修改事件
    # Within 2 表示每 2 秒轮询一次系统事件库
    watcher = c.watch_for(
        notification_type="Modification",
        wmi_class="Win32_NetworkAdapterConfiguration"
    )

    print("正在监听网卡变化... (按 Ctrl+C 退出)")

    try:
        while True:
            # 当有网卡配置变化时，这里会被触发
            change = watcher()
            # 获取网卡描述和当前的 IP 地址列表
            description = change.Description
            index = change.Index
            adapters = c.Win32_NetworkAdapter(PhysicalAdapter=True, Index=index)
            if adapters and len(adapters) > 0:
                adapter = adapters[0]

                if adapter.PNPDeviceID.startswith("USB"):
                    ip_addresses = change.IPAddress
                    interface_index = change.InterfaceIndex
                    ip_enabled = change.IPEnabled
                    mac_address = change.MACAddress

                    print(f"\n检测到USB网卡变化!")

                    print(f"网卡名称: {description},PNPDeviceID:{adapter.PNPDeviceID}")
                    print(
                        f"interface_index: {interface_index},ip_enabled={ip_enabled},index={index},mac_address={mac_address}")

                    if ip_enabled:
                        print(f"ip_address: {ip_addresses}")

                        send_thread = threading.Thread(target=start_sender, daemon=True, args=(interface_index,))
                        send_thread.start()
                    else:
                        if sock_sender:
                            sock_sender.close()
    except KeyboardInterrupt:
        print("停止监听。")


if __name__ == "__main__":
    recv_thread = threading.Thread(target=start_receive_udp_broadcast, daemon=True)
    recv_thread.start()
    if sys.platform.startswith('win'):
        print("当前系统是 Windows")
        windows_watch_ip_changes()
    elif sys.platform.startswith('linux'):
        print("当前系统是 Linux")
        linux_watch_ip_changes()

    elif sys.platform == 'darwin':
        print("当前系统是 macOS")
