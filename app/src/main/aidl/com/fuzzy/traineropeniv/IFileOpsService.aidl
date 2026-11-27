package com.fuzzy.traineropeniv;

interface IFileOpsService {
    void destroy() = 16777114;

    boolean exists(String path);
    boolean isDirectory(String path);
    boolean mkdirs(String path);
    long getFileSize(String path);
    String listDirJson(String path);

    boolean copyFile(String srcPath, String dstPath);
    boolean deletePath(String path);

    byte[] readBytes(String path, long offset, int length);
    boolean writeBytes(String path, long offset, in byte[] data);
    boolean appendBytes(String path, in byte[] data);

    String readText(String path);
    boolean writeText(String path, String content);

    String runShellCommand(String command);
}
