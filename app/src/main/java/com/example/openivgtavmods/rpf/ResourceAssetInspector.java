package com.example.openivgtavmods.rpf;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/** Conservative metadata checks for GTA V RAGE resource candidates. This is not a decoder/writer. */
public final class ResourceAssetInspector {
    private ResourceAssetInspector() {}

    public static String classify(String filename) {
        String n = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (n.endsWith(".yft")) return "YFT fragment resource";
        if (n.endsWith(".ytd")) return "YTD texture dictionary resource";
        if (n.endsWith(".ydr")) return "YDR drawable resource";
        if (n.endsWith(".ydd")) return "YDD drawable dictionary resource";
        if (n.endsWith(".ybn")) return "YBN collision resource";
        if (n.endsWith(".rpf")) return "Nested RPF archive";
        return "Unknown / non-resource extension";
    }

    /** Reads only the 16-byte RSC7 wrapper header; does not decode mapped pages or asset structures. */
    public static Header readRsc7Header(InputStream in) throws IOException {
        if (in == null) throw new IOException("Cannot open candidate file");
        byte[] h = new byte[16];
        int at = 0;
        while (at < h.length) {
            int n = in.read(h, at, h.length - at);
            if (n < 0) throw new IOException("File is shorter than the 16-byte RSC7 header");
            at += n;
        }
        long magic = u32(h, 0);
        if (magic != 0x37435352L) throw new IOException("RSC7 signature not found");
        return new Header(u32(h, 4), u32(h, 8), u32(h, 12));
    }

    private static long u32(byte[] b, int p) {
        return (b[p] & 255L) | ((b[p + 1] & 255L) << 8) | ((b[p + 2] & 255L) << 16) | ((b[p + 3] & 255L) << 24);
    }

    public static final class Header {
        public final long version, systemFlags, graphicsFlags;
        Header(long version, long systemFlags, long graphicsFlags) {
            this.version = version; this.systemFlags = systemFlags; this.graphicsFlags = graphicsFlags;
        }
        public String describe() {
            return "RSC7 wrapper detected\nVersion: 0x" + Long.toHexString(version) +
                    "\nSystem flags: 0x" + Long.toHexString(systemFlags) +
                    "\nGraphics flags: 0x" + Long.toHexString(graphicsFlags) +
                    "\nThis validates the wrapper only; resource page reconstruction and YFT/YTD decoding are not implemented.";
        }
    }
}
