/*
 * **** Copyright © 2015-2020 Shawn.XiaFei *****
 * Contact QQ: 930226956 (please include your information)
 * Contact email: shawn.xiafei@foxmail.com
 * WeChat subscription: Huihui's Rom Notes
 * Blog link: https://www.jianshu.com/u/22310adb59a8
 * Last modified: 2020-06-09 16:07
 * ********** All Rights Reserved. ************
 */

package com.verifone.maintenance.utils;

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
 * File operation utility class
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
     * @param src     Source file
     * @param dest    Destination file, need to handle the case where directory doesn't exist
     */
    public static long copy(AssetFileDescriptor src, File dest) throws IOException {
        try (FileChannel in = src.createInputStream().getChannel();
             FileChannel out = new FileOutputStream(dest).getChannel()) {
            return in.transferTo(src.getStartOffset(), src.getLength(), out);
            // Both methods work, note that AssetFileDescriptor has an offset
            //return out.transferFrom(in, 0, src.getLength());
        }
    }

    /**
     * @param context
     * @param src     Source file
     * @param dest    Destination file, need to handle the case where directory doesn't exist
     */
    public static long copyAsset(Context context, String src, String dest) throws IOException {
        return copy(context.getAssets().openFd(src), new File(dest));
    }

    /**
     * @param context
     * @param src     Source file
     * @param dest    Destination file, need to handle the case where directory doesn't exist
     */
    public static long copyAsset(Context context, String src, File dest) throws IOException {
        return copy(context.getAssets().openFd(src), dest);
    }

    /**
     * Copy asset resource only when needed
     * <br/>Use FileChannel to copy (4M takes about 40ms, while IO takes about 250ms)
     *
     * @param context Context
     * @param srcFile File under assets
     * @param dest    Destination file, execute (overwrite) copy if not exists or length is inconsistent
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
     * Copy asset resource only when needed
     * <br/>Use FileChannel to copy (4M takes about 40ms, while IO takes about 250ms)
     *
     * @param context  Context
     * @param srcFile  File under assets
     * @param destDir  Directory where destination file is located
     * @param destFile Destination file, execute (overwrite) copy if not exists or length is inconsistent
     */
    public static long copyAssetIfNeed(Context context, String srcFile, String destDir, String destFile) throws IOException {
        return copyAssetIfNeed(context, srcFile, new File(destDir, destFile));
    }

    /**
     * @param dir Create directory if needed
     * @return Creation result: 1 success, -1 failure, 0 no need to create
     */
    public static int mkdirsIfNeed(File dir) {
        if (null == dir) {
            return 0;   // No need to create
        }
        return dir.mkdirs() ? 1 : -1;
    }

    /**
     * @param pathname
     * @return Create new File, automatically handle directory issues
     */
    public static File newFile(String pathname) {
        File file = new File(pathname);
        mkdirsIfNeed(file.getParentFile());
        return file;
    }

    /**
     * @param parent
     * @param child
     * @return Create new File, automatically handle directory issues
     */
    public static File newFile(String parent, String child) {
        File file = new File(parent, child);
        mkdirsIfNeed(file.getParentFile());
        return file;
    }

    /**
     * @param parent
     * @param child
     * @return Create new File, automatically handle directory issues
     */
    public static File newFile(File parent, String child) {
        File file = new File(parent, child);
        mkdirsIfNeed(file.getParentFile());
        return file;
    }

    /**
     * @param uri
     * @return Create new File, automatically handle directory issues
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
     * Traditional IO way to read file to byte array
     *
     * @param filename File path
     * @return Byte array of file content
     * @throws IOException If file is too large or read error occurs
     */
    public static byte[] readToByteArray(String filename) throws IOException {
        File file = new File(filename);
        long fileSize = file.length();
        if (fileSize > Integer.MAX_VALUE) {
            throw new IOException("File too large: " + fileSize);
        }

        FileInputStream fi = new FileInputStream(file);
        byte[] buffer = new byte[(int) fileSize];
        int offset = 0;
        int numRead = 0;
        try {
            while (offset < buffer.length
                    && (numRead = fi.read(buffer, offset, buffer.length - offset)) >= 0) {
                offset += numRead;
            }
            // Ensure all data is read
            if (offset != buffer.length) {
                throw new IOException("Could not completely read file: " + file.getName());
            }
            return buffer;
        } finally {
            fi.close();
        }
    }


}
