package Internship.Management.System.document.storage;

import java.io.IOException;

public interface DocumentStorage {

    String store(byte[] pdf) throws IOException;

    byte[] read(String storageKey) throws IOException;

    void delete(String storageKey) throws IOException;
}