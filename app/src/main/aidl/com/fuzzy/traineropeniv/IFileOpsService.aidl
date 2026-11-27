package com.fuzzy.traineropeniv;

interface IFileOpsService {
    void destroy() = 16777114;

    boolean exists(String path) = 1;
    boolean isDirectory(String path) = 2;
    boolean mkdirs(String path) = 3;
    long getFileSize(String path) = 4;
    String listDirJson(String path) = 5;

    boolean copyFile(String srcPath, String dstPath) = 6;
    boolean deletePath(String path) = 7;

    byte[] readBytes(String path, long offset, int length) = 8;
    boolean writeBytes(String path, long offset, in byte[] data) = 9;
    boolean appendBytes(String path, in byte[] data) = 10;

    String readText(String path) = 11;
    boolean writeText(String path, String content) = 12;

    String runShellCommand(String command) = 13;
}
