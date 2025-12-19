/*
 * **** Copyright © 2015-2020 Shawn.XiaFei *****
 * 联系 QQ：930226956 (请备注您的信息)
 * 联系邮箱：shawn.xiafei@foxmail.com
 * 微信订阅：灰灰的Rom笔记
 * 博客链接：https://www.jianshu.com/u/22310adb59a8
 * 上次修改：2020-06-09 16:07
 * ********** All Rights Reserved. ************
 */

package com.android.diagnosis.utils;

import android.content.Context;
import android.content.res.AssetFileDescriptor;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;

/**
 * 文件操作工具类
 */
public class FileUtils {

    public static boolean writeFile(String filePath, String content) throws IOException {
        boolean res = true;
        File file = new File(filePath);
        File dir = new File(file.getParent());
        if (!dir.exists())
            dir.mkdirs();

        if (!file.exists()) {
            file.createNewFile();
        } else {
            file.delete();
            file.createNewFile();
        }
        FileWriter mFileWriter = new FileWriter(file, false);
        mFileWriter.write(content);
        mFileWriter.close();

        return res;
    }


    public static boolean writeFile(String filePath, byte[] data) throws IOException {
        boolean res = false;
        File file = new File(filePath);
        File dir = new File(file.getParent());
        if (!dir.exists())
            dir.mkdirs();

        try (FileOutputStream fos = new FileOutputStream(filePath)) {
            fos.write(data);

            Path path = Paths.get(filePath);
            Set<PosixFilePermission> perms = Files.readAttributes(path, PosixFileAttributes.class).permissions();
            perms.add(PosixFilePermission.OWNER_WRITE);
            perms.add(PosixFilePermission.OWNER_READ);
            perms.add(PosixFilePermission.OWNER_EXECUTE);
            perms.add(PosixFilePermission.GROUP_WRITE);
            perms.add(PosixFilePermission.GROUP_READ);
            perms.add(PosixFilePermission.GROUP_EXECUTE);
            perms.add(PosixFilePermission.OTHERS_READ);
            Files.setPosixFilePermissions(path, perms);

            res = true;
        } catch (IOException e) {
            e.printStackTrace();
            res = false;
        }
        return res;
    }


    public static long copy(InputStream src, OutputStream dest) throws IOException {
        final byte[] buffer = new byte[1024];
        try {
            int size = 0;
            int len;
            while ((len = src.read(buffer)) > 0) {
                dest.write(buffer, 0, len);
                size += len;
            }
            dest.flush();
            return size;
        } finally {
            src.close();
            dest.close();
        }
    }

    public static long copy(FileChannel src, FileChannel dest) throws IOException {
        try {
            return dest.transferFrom(src, 0, src.size());
        } finally {
            src.close();
            dest.close();
        }
    }

    public static long copy(FileInputStream src, FileOutputStream dest) throws IOException {
        return copy(src.getChannel(), dest.getChannel());
    }

    public static long copy(File src, File dest) throws IOException {
        return copy(new FileInputStream(src), new FileOutputStream(dest));
    }

    public static long copy(String src, String dest) throws IOException {
        return copy(new File(src), new File(dest));
    }

    /**
     * @param src
     * @param dest
     */
    public static long copy(AssetFileDescriptor src, File dest) throws IOException {
        try (FileChannel in = src.createInputStream().getChannel();
             FileChannel out = new FileOutputStream(dest).getChannel()) {
            return in.transferTo(src.getStartOffset(), src.getLength(), out);
            // 两种方法都可以，注意AssetFileDescriptor存在偏移量
            //return out.transferFrom(in, 0, src.getLength());
        }
    }

    /**
     * @param context
     * @param src     源文件
     * @param dest    目标文件，需要自行处理目录不存在的情况
     */
    public static long copyAsset(Context context, String src, String dest) throws IOException {
        return copy(context.getAssets().openFd(src), new File(dest));
    }

    /**
     * @param context
     * @param src     源文件
     * @param dest    目标文件，需要自行处理目录不存在的情况
     */
    public static long copyAsset(Context context, String src, File dest) throws IOException {
        return copy(context.getAssets().openFd(src), dest);
    }

    /**
     * 需要拷贝Asset资源时才进行拷贝
     * <br/>使用FileChannel拷贝（4M只要40ms左右，而IO要250ms左右）
     *
     * @param context 上下文
     * @param srcFile assets下的文件
     * @param dest    目的地文件，不存在，或者长度不一致则执行（覆盖）拷贝
     */
    public static long copyAssetIfNeed(Context context, String srcFile, File dest) throws IOException {
        AssetFileDescriptor afd = context.getAssets().openFd(srcFile);
        long length = dest.length();
        if (!dest.exists() || length != afd.getLength()) {
            return copy(afd, dest);
        }
        return length;
    }

    /**
     * 需要拷贝Asset资源时才进行拷贝
     * <br/>使用FileChannel拷贝（4M只要40ms左右，而IO要250ms左右）
     *
     * @param context  上下文
     * @param srcFile  assets下的文件
     * @param destDir  目的地文件所在的目录
     * @param destFile 目的地文件，不存在，或者长度不一致则执行（覆盖）拷贝
     */
    public static long copyAssetIfNeed(Context context, String srcFile, String destDir, String destFile) throws IOException {
        return copyAssetIfNeed(context, srcFile, new File(destDir, destFile));
    }

    /**
     * @param dir 根据需要决定是否创建目录
     * @return 创建结果：1成功，-1失败，0无需创建
     */
    public static int mkdirsIfNeed(File dir) {
        if (null == dir) {
            return 0;   // 不需要创建
        }
        return dir.mkdirs() ? 1 : -1;
    }

    /**
     * @param pathname
     * @return 新建File，自动处理目录问题
     */
    public static File newFile(String pathname) {
        File file = new File(pathname);
        mkdirsIfNeed(file.getParentFile());
        return file;
    }

    /**
     * @param parent
     * @param child
     * @return 新建File，自动处理目录问题
     */
    public static File newFile(String parent, String child) {
        File file = new File(parent, child);
        mkdirsIfNeed(file.getParentFile());
        return file;
    }

    /**
     * @param parent
     * @param child
     * @return 新建File，自动处理目录问题
     */
    public static File newFile(File parent, String child) {
        File file = new File(parent, child);
        mkdirsIfNeed(file.getParentFile());
        return file;
    }

    /**
     * @param uri
     * @return 新建File，自动处理目录问题
     */
    public static File newFile(URI uri) {
        File file = new File(uri);
        mkdirsIfNeed(file.getParentFile());
        return file;
    }

    public static String readString(String path) {
        String prop = "";
        try {
            BufferedReader reader = new BufferedReader(new FileReader(path));
            prop = reader.readLine();
        } catch (IOException e) {
            e.printStackTrace();
        }
        return prop;
    }

    public static String readAllString(String path) throws IOException {
        return new String(Files.readAllBytes(Paths.get(path)));
    }

    /**
     * the traditional io way
     *
     * @param filename
     * @return
     * @throws IOException
     */
    public static byte[] readToByteArray(String filename) throws IOException {
        File file = new File(filename);
        long fileSize = file.length();
        if (fileSize > Integer.MAX_VALUE) {
            System.out.println("file too big...");
            return null;
        }
        FileInputStream fi = new FileInputStream(file);
        byte[] buffer = new byte[(int) fileSize];
        int offset = 0;
        int numRead = 0;
        while (offset < buffer.length
                && (numRead = fi.read(buffer, offset, buffer.length - offset)) >= 0) {
            offset += numRead;
        }
        // 确保所有数据均被读取
        if (offset != buffer.length) {
            throw new IOException("Could not completely read file "
                    + file.getName());
        }
        fi.close();
        return buffer;
    }


}
