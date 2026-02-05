/*
 * Copyright (c) 2019. All Rights Reserved.
 * Last modified: 2019-07-31 16:02
 * Author: Shawn.XiaFei
 * Office email: shawn.xia@emdoor.com
 * Personal email: Shawn.XiaFei@foxmail.com
 * Personal blog: https://www.jianshu.com/u/22310adb59a8
 * Company: Shenzhen Emdoor Holding Co., Ltd
 * Copyright (c) Emdoor-Group.
 */

package com.verifone.maintenance.utils;

import android.os.SystemClock;
import android.util.Log;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Shell command execution utility
 */
public class ShellExecutor {
    private static final String TAG = "ShellExecutor";
    private Process process;
    private boolean synchronous;        // Whether synchronous. true: will block until completion or timeout. false: exec returns immediately.
    private boolean running = false;    // Whether shell is still running.
    private ReadWriteLock lock = new ReentrantReadWriteLock();  // Synchronization lock
    private StringBuffer result = new StringBuffer();           // Save execution result (StringBuffer is thread-safe)

    public ShellExecutor(boolean synchronous) {
        this.synchronous = synchronous;
    }

    public ShellExecutor() {
        this(true);
    }

    /**
     * 是否正在执行。未执行、执行完成，均返回 false。
     */
    public boolean isRunning() {
        return running;
    }

    /**
     * Get execution result
     */
    public String getResult() {
        Lock readLock = lock.readLock();
        readLock.lock();
        try {
            return result.toString().trim(); // Remove leading and trailing whitespace, e.g., newline at the end
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Execute command
     */
    public ShellExecutor exec(String command, final long timeout) {
        // LogUtils.e("Execute command: %s, timeout: %d", command, timeout);
        if (null == command || 0 == command.length()) {
            return this;
        }

        try {
            process = Runtime.getRuntime().exec("sh");
        } catch (Exception e) {
            return this;
        }

        running = true;
        final DataOutputStream os = new DataOutputStream(process.getOutputStream());
        try {
            os.write(command.getBytes());   // Write command
            os.writeBytes("\n");
            os.flush();
            os.writeBytes("exit\n");    // Exit shell process
            os.flush();
            os.close();                    // Close output stream

            if (timeout > 0) {
                new TimeoutThread(process, timeout).start();
                /*new Thread(new Runnable() {
                    @Override
                    public void run() {
                        SystemClock.sleep(timeout);
                        try {
                            int ret = process.exitValue();
                            LogUtils.e("等待超时，退出 Process: %d", ret);
                        }
                        catch (IllegalThreadStateException e) {
                            LogUtils.e("等待超时，退出 Process 失败，强制销毁。");
                            process.destroy();
                        }
                    }
                }).start();*/
            }

            final Thread t1 = new ISReaderThread(lock.writeLock(), process.getInputStream(), result);
            t1.setName("Success");
            t1.start();

            final Thread t2 = new ISReaderThread(lock.writeLock(), process.getErrorStream(), result);
            t2.setName("Error");
            t2.start();

            final Thread t3 = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        t1.join();
                        t2.join();
                        process.waitFor();
                    } catch (Exception e) {
                        e.printStackTrace();
                    } finally {
                        running = false;
                    }
                }
            });
            t3.start();

            if (synchronous) {
                t3.join();
            }
        } catch (Exception e) {
        }
        return this;
    }

    /**
     * Shell process execution timeout handler
     */
    private class TimeoutThread extends Thread {
        private Process process;
        private long timeoutMillis;

        private TimeoutThread(Process process, long timeoutMillis) {
            this.process = process;
            this.timeoutMillis = timeoutMillis;
        }

        @Override
        public void run() {
            super.run();
            SystemClock.sleep(timeoutMillis);
            try {
                process.exitValue();
            } catch (IllegalThreadStateException e) {
                Log.w(TAG, "Timeout waiting for process, destroying");
                process.destroy();
            }
        }
    }


    /**
     * Input stream reader thread
     */
    private class ISReaderThread extends Thread {
        private final Lock writeLock;
        private final BufferedReader reader;
        private final StringBuffer buffer;

        private ISReaderThread(final Lock writeLock, final InputStream is, final StringBuffer buffer) {
            this.writeLock = writeLock;
            this.reader = new BufferedReader(new InputStreamReader(is));
            this.buffer = buffer;
        }

        @Override
        public void run() {
            super.run();
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    writeLock.lock();
                    try {
                        buffer.append(line).append("\n");
                    } finally {
                        writeLock.unlock();
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error reading stream", e);
            } finally {
                try {
                    reader.close();
                } catch (Exception e) {
                    Log.w(TAG, "Error closing reader", e);
                }
            }
        }
    }

    public static String execSync(String command) {
        return new ShellExecutor().exec(command, 0).getResult();
    }

    public static String execSync(String command, Object... args) {
        return new ShellExecutor().exec(String.format(command, args), 0).getResult();
    }
}
