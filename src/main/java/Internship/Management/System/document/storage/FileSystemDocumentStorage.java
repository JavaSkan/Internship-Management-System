package Internship.Management.System.document.storage;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import java.io.IOException;
import java.nio.file.Files;
import org.springframework.stereotype.Component;

@Component
public class FileSystemDocumentStorage implements DocumentStorage {
    private final Path storageDirectory;

    public FileSystemDocumentStorage(
            @Value("${ims.documents.storage-dir:${user.home}/.ims/documents}")
            String storageDirectory) {
        this.storageDirectory = Path.of(storageDirectory);
    }

    @Override
    public String store(byte[] pdf) throws IOException {
        Files.createDirectories(storageDirectory);

        Path file = Files.createTempFile(storageDirectory, "document-", ".pdf");

        try {
            Files.write(file, pdf);
        } catch (IOException e) {
            Files.deleteIfExists(file);
            throw e;
        }

        return file.getFileName().toString();
    }

    private Path resolveFile(String storageKey) {
        if (storageKey == null ||
                !storageKey.matches("document-[A-Za-z0-9_-]+\\.pdf")) {
            throw new IllegalArgumentException("Invalid storage key.");
        }

        return storageDirectory.resolve(storageKey);
    }

    @Override
    public byte[] read(String storageKey) throws IOException {
        return Files.readAllBytes(resolveFile(storageKey));
    }

    @Override
    public void delete(String storageKey) throws IOException {
        Files.deleteIfExists(resolveFile(storageKey));
    }
}