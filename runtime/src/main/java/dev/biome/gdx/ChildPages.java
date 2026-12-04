package dev.biome.gdx;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

/** Order-sensitive continuation for a live sibling list. Other properties are read live. */
final class ChildPages {
    static final int MAX_RESUME_ROOTS = 32;
    private static final Pattern CURSOR = Pattern.compile("([0-9]{1,10})\\.([a-f0-9]{64})");
    private final String source = UUID.randomUUID().toString();

    record Page(int start, int end, String nextCursor) {}

    Page slice(String root, int count, int size, String cursor, IntFunction<String> idAt) {
        if (cursor.isEmpty() && count <= size) return new Page(0, count, "");
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
        update(digest, source);
        update(digest, root);
        for (int i = 0; i < count; i++) update(digest, idAt.apply(i));
        String revision = HexFormat.of().formatHex(digest.digest());
        int start = 0;
        if (!cursor.isEmpty()) {
            var match = CURSOR.matcher(cursor);
            if (!match.matches()) throw new IllegalArgumentException("Invalid child cursor");
            long offset = Long.parseLong(match.group(1));
            if (!revision.equals(match.group(2)) || offset <= 0 || offset >= count) {
                throw new ToolException("stale_cursor", "Child order or membership changed; restart without a cursor");
            }
            start = (int) offset;
        }
        int end = start + Math.min(size, count - start);
        return new Page(start, end, end == count ? "" : end + "." + revision);
    }

    private static void update(MessageDigest digest, String value) {
        digest.update((value.length() + ":").getBytes(StandardCharsets.UTF_8));
        digest.update(value.getBytes(StandardCharsets.UTF_8));
    }
}
