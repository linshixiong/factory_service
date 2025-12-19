/*
 * Copyright (c) 2019. All Rights Reserved.
 * 最后修改：2019-07-31 16:02
 * 作者昵称：Shawn.XiaFei
 * 办公邮箱：shawn.xia@emdoor.com
 * 个人邮箱：Shawn.XiaFei@foxmail.com
 * 个人博客：https://www.jianshu.com/u/22310adb59a8
 * 任职单位：深圳市亿道控股有限公司
 * Copyright (c) Emdoor-Group.
 */

package com.android.diagnosis.utils;

import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * shell 命令执行工具
 */
public class ShellExecutor {
    private Process process;
    private boolean synchronous;        //是否同步。true：会一直阻塞至完成或超时。false：exec 会立即返回。
    private boolean running = false;    //Shell 是否还在运行。
    private ReadWriteLock lock = new ReentrantReadWriteLock();  //同步锁
    private StringBuffer result = new StringBuffer();           //保存执行结果(StringBuffer 线程安全)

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
     * 获取执行结果
     */
    public String getResult() {
        Lock readLock = lock.readLock();
        readLock.lock();
        try {
            return result.toString().trim();//去除首尾空白字符，比如最后面的\n
        } finally {
            readLock.unlock();
        }
    }

    /**
     * 执行命令
     */
    public ShellExecutor exec(String command, final long timeout) {
        //LogUtils.e("执行命令d: %s, 超时等待:%d", command, timeout);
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
            os.write(command.getBytes());   //写入命令
            os.writeBytes("\n");
            os.flush();
            os.writeBytes("exit\n");    //退出 Shell 进程
            os.flush();
            os.close();                    //关闭输出流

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
     * Shell 进程执行等待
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
                int ret = process.exitValue();
            } catch (IllegalThreadStateException e) {
                process.destroy();
            }
        }
    }


    /**
     * 输入流读取线程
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
                    buffer.append(line).append("\n");
                    writeLock.unlock();
                }
            } catch (Exception e) {
            } finally {
                try {
                    reader.close();
                } catch (Exception e) {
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
