package dev.luis.asyncDisplay.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;

public final class ShippedFile {

    private ShippedFile() {
    }

    public static boolean refresh(Path file, byte[] shipped, Set<String> known, Path trash) throws IOException {
        if (!Files.isRegularFile(file)) return false;
        String current = hash(Files.readString(file, StandardCharsets.UTF_8));
        if (current.equals(hash(new String(shipped, StandardCharsets.UTF_8))) || !known.contains(current)) return false;
        Files.createDirectories(trash);
        Files.copy(file, trash.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temp, shipped);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        return true;
    }

    public static String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.replace("\r", "").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
