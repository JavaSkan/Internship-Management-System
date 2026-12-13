package Internship.Management.System.document;

import Internship.Management.System.account.Student;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "document")
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "document_id")
    private Long documentId;

    @Column(name = "file_name")
    private String fileName;
    @Column(name = "storage_key")
    private String storageKey;
    @Column(name = "file_size")
    private Long fileSize;
    @Column(name = "mime_type")
    private String mimeType;

    @Enumerated(EnumType.STRING)
    @Column(name = "type")
    private DocumentType type;

    @Column(name = "uploaded_at")
    private LocalDateTime uploadedAt;

    @ManyToOne
    @JoinColumn(name = "student_id")
    private Student profileOwner;

    protected Document() {
    }

    public Document(
            String fileName,
            String storageKey,
            Long fileSize,
            String mimeType,
            DocumentType type) {

        this.fileName = fileName;
        this.storageKey = storageKey;
        this.fileSize = fileSize;
        this.mimeType = mimeType;
        this.type = type;
        this.uploadedAt = LocalDateTime.now();
    }

    public Long getDocumentId() {
        return documentId;
    }

    public String getFileName() {
        return fileName;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public String getMimeType() {
        return mimeType;
    }

    public DocumentType getType() {
        return type;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }

    public Student getProfileOwner() {
        return profileOwner;
    }

    public void setProfileOwner(Student student) {
        this.profileOwner = student;
    }

    public boolean isCV() {
        return type == DocumentType.CV;
    }

    public boolean isProfileDocument() {
        return profileOwner != null;
    }

}
