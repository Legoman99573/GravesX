package dev.cwhead.GravesXProxy.config;

import dev.cwhead.GravesXCommon.network.NetworkKey;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

/**
 * Reads the network key from proxy-key.txt, generating the file with a new key when it does not exist.
 */
public final class KeyFile {
    /**
     * Name of the key file in the proxy plugin's data folder.
     */
    public static final String FILE_NAME = "proxy-key.txt";

    /**
     * The loaded key and whether it was just generated.
     *
     * @param key the network key
     * @param generated true if the file did not exist and the key was just generated
     */
    public record Result(NetworkKey key, boolean generated) {}

    /**
     * Static helper; not instantiated.
     */
    private KeyFile() {}

    /**
     * Reads the key from proxy-key.txt, or creates the file with a new key if it does not exist.
     *
     * @param dataDir the proxy plugin's data folder, where proxy-key.txt lives
     * @return the key, and whether it was generated
     * @throws IOException if the file cannot be read or written
     * @throws IllegalArgumentException if the file exists but holds no valid key
     */
    public static Result loadOrCreate(Path dataDir) throws IOException {
        Files.createDirectories(dataDir);
        Path file = dataDir.resolve(FILE_NAME);

        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#"))
                    continue;
                return new Result(NetworkKey.parse(trimmed), false);
            }
            throw new IllegalArgumentException(FILE_NAME + " contains no key");
        }

        NetworkKey key = NetworkKey.generate();
        List<String> lines = List.of(
                "# GravesX network key. Keep this secret: anyone with it can send GravesX network messages.",
                "# Put the key below in settings.integration.proxy.key in plugins/GravesX/config/config.yml",
                "# on every backend server, then restart them or run /graves reload.",
                "# Delete this file and restart the proxy to generate a new key (then update every server).",
                key.encode());

        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            // Owner read/write only, set atomically when the file is created.
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            Files.write(file, lines, StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING);
        } else {
            Files.write(file, lines, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        }

        return new Result(key, true);
    }
}
