package za.co.brightway.platform.branding.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Object-storage abstraction. Keys are namespaced per tenant:
 * businesses/{businessId}/... The production S3-compatible implementation
 * arrives with infrastructure (Phase 5); this local-filesystem version is
 * the dev/test implementation.
 */
public interface StoragePort {

    String put(String key, byte[] content, String contentType) throws IOException;

    InputStream get(String key) throws IOException;

    @Component
    class LocalFilesystem implements StoragePort {

        private final Path root;

        public LocalFilesystem(@Value("${brightway.storage.root:./var/storage}") String root) {
            this.root = Path.of(root).toAbsolutePath().normalize();
        }

        @Override
        public String put(String key, byte[] content, String contentType) throws IOException {
            Path target = root.resolve(key).normalize();
            if (!target.startsWith(root)) {
                throw new IOException("Illegal storage key");
            }
            Files.createDirectories(target.getParent());
            Files.write(target, content);
            return key;
        }

        @Override
        public InputStream get(String key) throws IOException {
            Path target = root.resolve(key).normalize();
            if (!target.startsWith(root) || !Files.exists(target)) {
                throw new IOException("Object not found: " + key);
            }
            return Files.newInputStream(target);
        }
    }
}
