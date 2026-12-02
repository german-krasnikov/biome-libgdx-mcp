package dev.biome.gdx;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

final class HostTexture {
    private static final int BYTE_LIMIT = 16 * 1024 * 1024;
    private static final int DIMENSION_LIMIT = 4096;
    private static final long PIXEL_LIMIT = 4_194_304L;
    private static final Set<String> TYPES = Set.of("png", "jpg", "jpeg");

    private HostTexture() {}

    static boolean supports(String name) {
        return TYPES.contains(HostFiles.extension(name));
    }

    static byte[] readValidated(Path path) throws IOException {
        if (!supports(path.getFileName().toString()) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                || Files.size(path) > BYTE_LIMIT) {
            throw new IllegalArgumentException("Expected a PNG or JPEG asset up to 16 MiB");
        }
        byte[] bytes;
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            bytes = input.readNBytes(BYTE_LIMIT + 1);
        }
        if (bytes.length > BYTE_LIMIT) throw new IllegalArgumentException("Texture exceeds 16 MiB");

        try (var image = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(image);
            if (!readers.hasNext()) throw new IllegalArgumentException("Expected a valid image asset");
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!TYPES.contains(format)) throw new IllegalArgumentException("Expected a PNG or JPEG image");
                reader.setInput(image, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > DIMENSION_LIMIT || height > DIMENSION_LIMIT
                        || (long) width * height > PIXEL_LIMIT) {
                    throw new IllegalArgumentException("Texture exceeds the dimension or 4 megapixel limit");
                }
            } finally {
                reader.dispose();
            }
        }
        return bytes;
    }
}
