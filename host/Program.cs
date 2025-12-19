using System;
using System.Net.NetworkInformation;

class Program
{
    static void Main(string[] args)
    {
        Console.WriteLine("--- 正在监听网卡状态变化 (按任意键退出) ---");

        // 1. 订阅地址改变事件（例如 IP 地址变动）
        NetworkChange.NetworkAddressChanged += OnNetworkAddressChanged;

        // 2. 订阅可用性改变事件（例如 网线拔插、WiFi 断开/连接）
        NetworkChange.NetworkAvailabilityChanged += OnNetworkAvailabilityChanged;

        // 保持程序运行
        Console.ReadKey();

        // 取消订阅（良好的编程习惯）
        NetworkChange.NetworkAddressChanged -= OnNetworkAddressChanged;
        NetworkChange.NetworkAvailabilityChanged -= OnNetworkAvailabilityChanged;
    }

    private static void OnNetworkAvailabilityChanged(object? sender, NetworkAvailabilityEventArgs e)
    {
        if (e.IsAvailable)
        {
            Console.WriteLine($"[{DateTime.Now}] 网络已连接 (Network Available)");
        }
        else
        {
            Console.WriteLine($"[{DateTime.Now}] 网络已断开 (Network Unavailable)");
        }
    }

    private static void OnNetworkAddressChanged(object? sender, EventArgs e)
    {
        Console.WriteLine($"[{DateTime.Now}] 检测到网络地址或网卡配置变化：");
        
        // 打印当前所有活跃的网卡信息
        ShowNetworkInterfaces();
    }

    private static void ShowNetworkInterfaces()
    {
        foreach (NetworkInterface ni in NetworkInterface.GetAllNetworkInterfaces())
        {
            // 过滤掉回环网卡和虚拟网卡（可选）
            if (ni.OperationalStatus == OperationalStatus.Up && ni.Description.Contains("USB"))
            {
                Console.WriteLine($" - 接口名称: {ni.Name}");
                Console.WriteLine($"   描述: {ni.Description}");
                Console.WriteLine($"   类型: {ni.NetworkInterfaceType}");
                Console.WriteLine($"   状态: {ni.OperationalStatus}");
                Console.WriteLine(" -----------------------------------");
            }
        }
    }
}