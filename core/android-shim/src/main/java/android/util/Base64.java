package android.util;

import java.nio.charset.StandardCharsets;

/**
 * android.util.Base64 on java.util.Base64. Decoding, like Android's, accepts both alphabets, missing
 * padding and whitespace; encoding follows the flags (NO_PADDING, NO_WRAP, CRLF, URL_SAFE).
 */
public final class Base64 {
    public static final int DEFAULT = 0;
    public static final int NO_PADDING = 1;
    public static final int NO_WRAP = 2;
    public static final int CRLF = 4;
    public static final int URL_SAFE = 8;
    public static final int NO_CLOSE = 16;

    private Base64() {
    }

    public static byte[] decode(String str, int flags) {
        String clean = str.replaceAll("[\\s=]", "").replace('-', '+').replace('_', '/');
        int rem = clean.length() % 4;
        if (rem == 1) throw new IllegalArgumentException("bad base-64");
        if (rem > 0) clean = clean + "==".substring(0, 4 - rem);
        try {
            return java.util.Base64.getDecoder().decode(clean);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("bad base-64", e);
        }
    }

    public static byte[] decode(byte[] input, int flags) {
        return decode(new String(input, StandardCharsets.ISO_8859_1), flags);
    }

    public static byte[] decode(byte[] input, int offset, int len, int flags) {
        return decode(new String(input, offset, len, StandardCharsets.ISO_8859_1), flags);
    }

    public static String encodeToString(byte[] input, int flags) {
        return encodeToString(input, 0, input.length, flags);
    }

    public static String encodeToString(byte[] input, int offset, int len, int flags) {
        java.util.Base64.Encoder encoder = (flags & URL_SAFE) != 0 ? java.util.Base64.getUrlEncoder() : java.util.Base64.getEncoder();
        if ((flags & NO_PADDING) != 0) encoder = encoder.withoutPadding();
        byte[] slice = java.util.Arrays.copyOfRange(input, offset, offset + len);
        String out = encoder.encodeToString(slice);
        if ((flags & NO_WRAP) != 0) return out;
        String newline = (flags & CRLF) != 0 ? "\r\n" : "\n";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < out.length(); i += 76) {
            sb.append(out, i, Math.min(out.length(), i + 76)).append(newline);
        }
        return sb.toString();
    }

    public static byte[] encode(byte[] input, int flags) {
        return encodeToString(input, flags).getBytes(StandardCharsets.US_ASCII);
    }

    public static byte[] encode(byte[] input, int offset, int len, int flags) {
        return encodeToString(input, offset, len, flags).getBytes(StandardCharsets.US_ASCII);
    }
}
