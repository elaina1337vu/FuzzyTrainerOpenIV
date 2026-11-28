package com.example.openivgtavmods.rpf;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/** Read-only RPF7/OPEN table-of-contents reader. It never writes to source archives. */
public final class Rpf7Reader {
    private static final long MAGIC_RPF7 = 0x52504637L;
    private static final long DIRECTORY_MARKER = 0x7FFFFF00L;
    private static final long ENCRYPTION_NONE = 0L;
    private static final long ENCRYPTION_OPEN = 0x4E45504FL;
    private static final int BLOCK_SIZE = 512;
    private static final int MAX_ENTRIES = 1_000_000;
    private static final long MAX_NAME_BYTES = 64L * 1024L * 1024L;

    public static final class Entry {
        public final String name;
        public final String path;
        public final String type;
        public final long dataOffset;
        public final long storedSize;
        public final long unpackedSize;
        public final long encryptionType;
        public final long systemFlags;
        public final long graphicsFlags;
        public final boolean compressed;
        public final int index;

        Entry(String name, String path, String type, long dataOffset, long storedSize,
              long unpackedSize, long encryptionType, long systemFlags, long graphicsFlags, boolean compressed, int index) {
            this.name = name; this.path = path; this.type = type; this.dataOffset = dataOffset;
            this.storedSize = storedSize; this.unpackedSize = unpackedSize;
            this.encryptionType = encryptionType; this.systemFlags = systemFlags; this.graphicsFlags = graphicsFlags; this.compressed = compressed; this.index = index;
        }
        public boolean isDirectory() { return "DIR".equals(type); }
        public boolean isRpf() { return !isDirectory() && name.toLowerCase(java.util.Locale.ROOT).endsWith(".rpf"); }
    }

    private final File archive;
    private final List<Entry> entries;
    private final long encryption;
    private final int entryCount;

    private Rpf7Reader(File archive, List<Entry> entries, long encryption, int entryCount) {
        this.archive = archive; this.entries = Collections.unmodifiableList(entries);
        this.encryption = encryption; this.entryCount = entryCount;
    }

    public File getArchive() { return archive; }
    public List<Entry> getEntries() { return entries; }
    public long getEncryption() { return encryption; }
    public int getEntryCount() { return entryCount; }

    public static Rpf7Reader open(File file) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("Archive file not found");
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            if (raf.length() < 16) throw new IOException("RPF header is truncated");
            long magic = readU32(raf);
            if (magic != MAGIC_RPF7) throw new IOException("Not an RPF7 archive (expected GTA V RPF7)");
            long countLong = readU32(raf);
            long nameField = readU32(raf);
            long nameLength = nameField & 0x0FFFFFFFL;
            long encryption = readU32(raf);
            if (countLong < 1 || countLong > MAX_ENTRIES) throw new IOException("Invalid RPF entry count: " + countLong);
            if (nameLength > MAX_NAME_BYTES) throw new IOException("Name table is too large");
            if (encryption != ENCRYPTION_NONE && encryption != ENCRYPTION_OPEN) {
                throw new IOException("Encrypted RPF table is not supported by this read-only viewer (flag 0x" + Long.toHexString(encryption) + ")");
            }
            int count = (int) countLong;
            long entriesBytes = countLong * 16L;
            long namesStart = 16L + entriesBytes;
            if (namesStart + nameLength > raf.length()) throw new IOException("RPF table extends beyond end of file");
            byte[] rawEntries = new byte[(int) entriesBytes];
            byte[] names = new byte[(int) nameLength];
            raf.seek(16); raf.readFully(rawEntries); raf.readFully(names);

            EntryRaw[] raw = new EntryRaw[count];
            for (int i = 0; i < count; i++) raw[i] = parseRaw(rawEntries, i, names);
            List<Entry> flattened = new ArrayList<>();
            boolean[] visiting = new boolean[count];
            EntryRaw root = raw[0];
            if (!root.directory) throw new IOException("RPF root entry is not a directory");
            appendChildren(raw, root, "", flattened, visiting, raf.length());
            return new Rpf7Reader(file, flattened, encryption, count);
        }
    }

    private static final class EntryRaw {
        String name; boolean directory; int childStart; int childCount; String type;
        long offset; long stored; long unpacked; long encryption; long systemFlags; long graphicsFlags; boolean compressed; int index;
    }

    private static EntryRaw parseRaw(byte[] table, int index, byte[] names) throws IOException {
        int p = index * 16;
        long first = u32(table, p);
        long second = u32(table, p + 4);
        EntryRaw r = new EntryRaw(); r.index = index;
        if (second == DIRECTORY_MARKER) {
            long nameOffset = first;
            r.directory = true; r.type = "DIR";
            r.childStart = checkedInt(u32(table, p + 8), "directory child index");
            r.childCount = checkedInt(u32(table, p + 12), "directory child count");
            r.name = readName(names, nameOffset);
        } else if ((second & 0x80000000L) == 0) {
            int nameOffset = u16(table, p);
            long compressedSize = u24(table, p + 2);
            long blockOffset = u24(table, p + 5) & 0x7FFFFFL;
            r.directory = false; r.type = "BIN"; r.name = readName(names, nameOffset);
            r.offset = blockOffset * BLOCK_SIZE;
            r.stored = compressedSize;
            r.unpacked = u32(table, p + 8);
            r.encryption = u32(table, p + 12);
            r.compressed = compressedSize != 0;
            if (!r.compressed) r.stored = r.unpacked;
        } else {
            int nameOffset = u16(table, p);
            long compressedSize = u24(table, p + 2);
            long blockOffset = u24(table, p + 5) & 0x7FFFFFL;
            r.directory = false; r.type = "RSC"; r.name = readName(names, nameOffset);
            r.offset = blockOffset * BLOCK_SIZE; r.stored = compressedSize;
            r.unpacked = -1; r.encryption = -1; r.systemFlags = u32(table, p + 8); r.graphicsFlags = u32(table, p + 12); r.compressed = compressedSize != 0;
        }
        return r;
    }

    private static void appendChildren(EntryRaw[] raw, EntryRaw dir, String parent,
                                       List<Entry> out, boolean[] visiting, long archiveLength) throws IOException {
        long end = (long) dir.childStart + dir.childCount;
        if (dir.childStart < 0 || dir.childCount < 0 || end > raw.length) throw new IOException("Invalid directory range at entry " + dir.index);
        if (visiting[dir.index]) throw new IOException("Directory loop detected");
        visiting[dir.index] = true;
        for (int i = dir.childStart; i < end; i++) {
            EntryRaw r = raw[i];
            String path = parent.isEmpty() ? r.name : parent + "/" + r.name;
            if (r.directory) {
                out.add(new Entry(r.name, path, "DIR", 0, 0, 0, 0, 0, 0, false, r.index));
                appendChildren(raw, r, path, out, visiting, archiveLength);
            } else {
                if (r.offset < 0 || r.stored < 0 || r.offset > archiveLength || r.stored > archiveLength - r.offset) {
                    throw new IOException("Entry data range is outside archive: " + path);
                }
                out.add(new Entry(r.name, path, r.type, r.offset, r.stored, r.unpacked,
                        r.encryption, r.systemFlags, r.graphicsFlags, r.compressed, r.index));
            }
        }
        visiting[dir.index] = false;
    }

    /** Copies a binary entry to a temporary file. Supports unencrypted raw-DEFLATE entries. */
    public File extractBinaryTo(File destination, Entry entry) throws IOException {
        if (entry == null || entry.isDirectory() || !"BIN".equals(entry.type)) throw new IOException("Only binary RPF entries can be extracted by this version");
        if (entry.encryptionType != 0) throw new IOException("Encrypted file entries are not supported yet");
        if (entry.unpackedSize < 0 || entry.unpackedSize > 512L * 1024L * 1024L) throw new IOException("Entry exceeds the 512 MiB safety limit");
        try (RandomAccessFile raf = new RandomAccessFile(archive, "r")) {
            raf.seek(entry.dataOffset);
            try (FileOutputStream fos = new FileOutputStream(destination);
                 BufferedOutputStream out = new BufferedOutputStream(fos)) {
                if (entry.compressed) {
                    LimitedInputStream limited = new LimitedInputStream(archive, entry.dataOffset, entry.storedSize);
                    try (InflaterInputStream inflater = new InflaterInputStream(limited, new Inflater(true), 64 * 1024)) {
                        copyExactly(inflater, out, entry.unpackedSize);
                    }
                } else {
                    byte[] buffer = new byte[64 * 1024]; long remaining = entry.unpackedSize;
                    while (remaining > 0) { int n = (int)Math.min(buffer.length, remaining); raf.readFully(buffer, 0, n); out.write(buffer, 0, n); remaining -= n; }
                }
            }
        } catch (IOException e) {
            // Avoid leaving a partial extraction that could be mistaken for a valid archive.
            //noinspection ResultOfMethodCallIgnored
            destination.delete();
            throw e;
        }
        return destination;
    }

    private static void copyExactly(java.io.InputStream in, java.io.OutputStream out, long expected) throws IOException {
        byte[] b = new byte[64 * 1024]; long total = 0; int n;
        while ((n = in.read(b)) != -1) { total += n; if (total > expected) throw new IOException("Inflated data exceeds declared size"); out.write(b, 0, n); }
        if (total != expected) throw new IOException("Inflated size mismatch: expected " + expected + ", got " + total);
    }

    private static final class LimitedInputStream extends java.io.InputStream {
        private final FileInputStream in; private long remaining;
        LimitedInputStream(File file, long offset, long length) throws IOException { in = new FileInputStream(file); long skipped = 0; while (skipped < offset) { long n = in.skip(offset - skipped); if (n <= 0) throw new IOException("Cannot seek to entry data"); skipped += n; } remaining = length; }
        @Override public int read() throws IOException { if (remaining <= 0) return -1; int v = in.read(); if (v >= 0) remaining--; return v; }
        @Override public int read(byte[] b, int off, int len) throws IOException { if (remaining <= 0) return -1; int n = in.read(b, off, (int)Math.min(len, remaining)); if (n > 0) remaining -= n; return n; }
        @Override public void close() throws IOException { in.close(); }
    }

    private static String readName(byte[] names, long offset) throws IOException {
        if (offset < 0 || offset >= names.length) throw new IOException("Invalid name-table offset: " + offset);
        int start = (int)offset, end = start;
        while (end < names.length && names[end] != 0) end++;
        return new String(names, start, end - start, StandardCharsets.UTF_8);
    }
    private static int checkedInt(long v, String label) throws IOException { if (v > Integer.MAX_VALUE) throw new IOException("Invalid " + label); return (int)v; }
    private static long readU32(RandomAccessFile f) throws IOException { return Integer.toUnsignedLong(Integer.reverseBytes(f.readInt())); }
    private static long u32(byte[] b, int p) { return Integer.toUnsignedLong((b[p]&255) | ((b[p+1]&255)<<8) | ((b[p+2]&255)<<16) | ((b[p+3]&255)<<24)); }
    private static int u16(byte[] b, int p) { return (b[p]&255) | ((b[p+1]&255)<<8); }
    private static long u24(byte[] b, int p) { return (b[p]&255L) | ((b[p+1]&255L)<<8) | ((b[p+2]&255L)<<16); }
}
