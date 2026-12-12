package Internship.Management.System.document;

import Internship.Management.System.account.Student;
import Internship.Management.System.application.Application;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long documentId;

    private String fileName;
    private String storageKey;
    private Long fileSize;
    private String mimeType;

    @Enumerated(EnumType.STRING)
    private DocumentType type;

    private LocalDateTime uploadedAt;

    @ManyToOne
    @JoinColumn(name = "student_id")
    private Student profileOwner;

    @ManyToMany(mappedBy = "submittedDocuments")
    private Set<Application> applications = new HashSet<>();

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

    public boolean isAttachedToApplication() {
        return !applications.isEmpty();
    }

    public Set<Application> getApplications() {
        return Set.copyOf(applications);
    }
}