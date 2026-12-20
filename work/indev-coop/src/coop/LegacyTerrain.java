package coop;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;

/** The raw block layout shared by early RubyDung clients and their PCMP servers. */
final class LegacyTerrain {
    static final int WIDTH = 256;
    static final int HEIGHT = 64;
    static final int LENGTH = 256;
    private static final int VOLUME = WIDTH * HEIGHT * LENGTH;

    static boolean isRubyDung(Path file) {
        try (DataInputStream input = rubyInput(file)) {
            byte[] buffer = new byte[8192];
            for (int remaining = VOLUME; remaining > 0; remaining -= buffer.length) {
                input.readFully(buffer);
            }
            return input.read() == -1;
        } catch (IOException invalid) {
            return false;
        }
    }

    static byte[] readRubyDung(Path file) throws IOException {
        try (DataInputStream input = rubyInput(file)) {
            byte[] blocks = new byte[VOLUME];
            input.readFully(blocks);
            if (input.read() != -1) throw new IOException("Unexpected data after RubyDung terrain in " + file);
            return blocks;
        }
    }

    private static DataInputStream rubyInput(Path file) throws IOException {
        java.io.InputStream source = new java.io.BufferedInputStream(Files.newInputStream(file));
        try {
            return new DataInputStream(new GZIPInputStream(source));
        } catch (IOException invalid) {
            source.close();
            throw invalid;
        }
    }

    private LegacyTerrain() {}
}
