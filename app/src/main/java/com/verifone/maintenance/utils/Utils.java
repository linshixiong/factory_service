package com.verifone.maintenance.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.text.format.Formatter;
import android.util.Log;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

public class Utils {

    private static final String TAG = "Utils";

    public static byte[] intToByte4(int i) {
        byte[] targets = new byte[4];
        targets[3] = (byte) (i & 0xFF);
        targets[2] = (byte) (i >> 8 & 0xFF);
        targets[1] = (byte) (i >> 16 & 0xFF);
        targets[0] = (byte) (i >> 24 & 0xFF);
        return targets;
    }

    public static int getLeftNum(byte b, int length) {
        return b >> (8 - length);
    }


    public static int getRightNum(byte b, int length) {
        byte mv = (byte) (0xff >> (8 - length));
        return b & mv;
    }

    public static byte[] hexToBytes(String hex) {

        if (hex.isEmpty()) {
            return null;
        } else {
            hex = hex.replace(" ", "");
            byte[] result = new byte[hex.length() / 2];
            int j = 0;
            for (int i = 0; i < hex.length(); i += 2) {
                result[j++] = (byte) Integer.parseInt(hex.substring(i, i + 2), 16);
            }
            return result;
        }
    }


    public static String encodeHexString(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (byte b : data) {
            sb.append(String.format("%02X ", b));
        }
        return sb.toString().trim();
    }

    public static byte[] subByte(byte[] b, int off, int length) {

        byte[] b1 = new byte[length];

        System.arraycopy(b, off, b1, 0, length);
        return b1;
    }

    public static String bytesToString(byte[] data, String charsetName) {
        String res = null;
        try {
            res = new String(data, charsetName);
        } catch (UnsupportedEncodingException e) {
            throw new RuntimeException(e);
        }
        return res;
    }

    public static byte[] readFileData(File file) {
        if (file.isFile()) {
            FileInputStream fis = null;
            try {
                fis = new FileInputStream(file);
                byte[] buffer = new byte[1024];
                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                int len = 0;
                while ((len = fis.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, len);
                }
                return outputStream.toByteArray();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return null;
    }

    public static short byteToShortLittle(byte[] b) {
        return (short) (((b[1] << 8) | b[0] & 0xff));
    }

    public static void write(String value, String path) {
        try {
            BufferedWriter bufWriter = null;
            bufWriter = new BufferedWriter(new FileWriter(path));
            bufWriter.write(value);
            bufWriter.close();

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void write(byte[] data, String path) {
        try {
            FileOutputStream out = new FileOutputStream(path);
            FileChannel fileChannel = out.getChannel();
            fileChannel.write(ByteBuffer.wrap(data));
            fileChannel.force(true);
            fileChannel.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void sendBroadCastToCenter(String broadCastIP, int port, String data) {
        DatagramSocket theSocket = null;
        try {
            InetAddress server = InetAddress.getByName(broadCastIP);
            theSocket = new DatagramSocket();
            DatagramPacket theOutput = new DatagramPacket(data.getBytes(), data.length(), server, port);
            theSocket.send(theOutput);
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            if (theSocket != null)
                theSocket.close();
        }
    }

    public static String[] getCurrentNetworkAddress(Context context) {
        ConnectivityManager connectivityManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        String[] ipaddress = new String[2];
        if (connectivityManager != null) {
            Network network = connectivityManager.getActiveNetwork();
            NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
            String networkInterfaceName = null;
            if (capabilities != null) {
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    networkInterfaceName = "wlan0";
                } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                    networkInterfaceName = "eth0";
                }
            }

            if (networkInterfaceName != null) {
                try {
                    List<NetworkInterface> networkInterfaces = Collections.list(NetworkInterface.getNetworkInterfaces());
                    for (NetworkInterface networkInterface : networkInterfaces) {
                        String name = networkInterface.getName();
                        if (name.equals(networkInterfaceName)) {

                            Enumeration<InetAddress> enInetAddress = networkInterface.getInetAddresses();
                            String ipv4 = "";
                            String ipv6 = "";
                            while (enInetAddress.hasMoreElements()) {
                                InetAddress inetAddress = enInetAddress.nextElement();
                                if (inetAddress instanceof Inet4Address) {
                                    ipv4 = inetAddress.getHostAddress();
                                    ipaddress[0] = ipv4;
                                }
                                if (inetAddress instanceof Inet6Address) {
                                    if (inetAddress.getAddress().length == 16) {
                                        ipv6 = inetAddress.getHostAddress();
                                        ipaddress[0] = ipv6;
                                    }
                                }
                            }
                        }
                    }
                } catch (SocketException e) {
                    e.printStackTrace();
                }
            }
        }
        return ipaddress;
    }
}
