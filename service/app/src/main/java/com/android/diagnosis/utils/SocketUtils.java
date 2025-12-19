package com.android.diagnosis.utils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;

public class SocketUtils {

    private Socket socket = null;
    private InputStream mInputStream = null;
    private BufferedReader reader = null;
    private PrintWriter writer = null;
    private OnMessageReceivedListener messageListener;

    public SocketUtils(String serverIpAddress, int serverPort) {
        try {
            socket = new Socket();
            SocketAddress socAddress = new InetSocketAddress(serverIpAddress, serverPort);
            socket.connect(socAddress, 800);
            // 启动心跳线程
            socket.setKeepAlive(true);
            mInputStream = socket.getInputStream();
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void setOnMessageReceivedListener(OnMessageReceivedListener listener) {
        this.messageListener = listener;
    }

    public void startListening() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                char[] buffer = new char[1024];  // Adjust the buffer size as needed
                byte[] arrayOfByte = new byte[1024];
                StringBuilder stringBuilder = new StringBuilder();
                try {
                    while (!socket.isClosed()) {
                        //方法一：读行
                        String receivedMessage = reader.readLine();
                        if (receivedMessage != null && messageListener != null) {
                            messageListener.onMessageReceived(receivedMessage);
                        }
                        //方法二：基于字符的读取或基于字节的读取
                        int bytesRead = reader.read(buffer, 0, buffer.length);
                        if (bytesRead != -1) {
                            stringBuilder.append(buffer, 0, bytesRead);
                        } else {
                            // End of stream or connection closed
                            if (stringBuilder.length() > 0 && messageListener != null) {
                                // Process the entire content at once
                                messageListener.onMessageReceived(stringBuilder.toString());
                            }

                            // Optionally, notify listener about connection loss
                            if (messageListener != null) {
                                messageListener.onConnectionLost();
                            }
                            break;
                        }
                        //方法三：基于字符的读取或基于字节的读取,如果bytesRead一直不返回-1，可以尝试替换以下方法
                        if (mInputStream.available() > 0) {
                            String str = new String(arrayOfByte, 0, mInputStream.read(arrayOfByte));
                            if (str.length() > 0 && messageListener != null) {
                                // Process the entire content at once
                                messageListener.onMessageReceived(str);
                            }
                        }
                    }
                } catch (IOException e) {
                    e.printStackTrace();
                    // 处理连接中断的情况
                    if (messageListener != null) {
                        messageListener.onConnectionLost();
                    }
                }
            }
        }).start();
    }

    public void sendMessage(String message) {
        if (socket != null && socket.isConnected()) {
            writer.println(message);
        }
    }

    public void closeConnection() {
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public interface OnMessageReceivedListener {
        void onMessageReceived(String message);

        void onConnectionLost();
    }
}

