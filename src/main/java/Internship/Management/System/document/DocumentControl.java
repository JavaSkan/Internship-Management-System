package Internship.Management.System.document;

import Internship.Management.System.account.Student;
import Internship.Management.System.account.User;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.application.ApplicationControl;
import Internship.Management.System.document.storage.DocumentStorage;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.NoSuchElementException;
import java.util.Objects;

@Service
public class DocumentControl {

    private final DocumentRepository documentRepository;
    private final DocumentStorage documentStorage;
    private final UserRepository userRepository;
    private final ApplicationControl applicationControl;

    public DocumentControl(
            DocumentRepository documentRepository,
            DocumentStorage documentStorage,
            UserRepository userRepository,
            ApplicationControl applicationControl) {

        this.documentRepository = documentRepository;
        this.documentStorage = documentStorage;
        this.userRepository = userRepository;
        this.applicationControl = applicationControl;
    }

    private Student managedStudent(Student student) {
        if (student == null) {
            throw new SecurityException("Student is required.");
        }

        User user = userRepository.findById(student.getUserId())
                .orElseThrow(() ->
                        new NoSuchElementException("Student not found."));

        if (!(user instanceof Student currentStudent)) {
            throw new SecurityException("Student account required.");
        }

        return currentStudent;
    }

    private byte[] validatePdf(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File is required.");
        }

        if (file.getSize() > 5 * 1024 * 1024) {
            throw new IllegalArgumentException("File exceeds 5 MB.");
        }

        byte[] pdf = file.getBytes();

        if (pdf.length < 5 ||
                !new String(pdf, 0, 5, StandardCharsets.US_ASCII)
                        .equals("%PDF-")) {

            throw new IllegalArgumentException("Only PDF files are allowed.");
        }

        return pdf;
    }

    private Document persistDocument(
            Student profileOwner,
            MultipartFile file,
            DocumentType type) throws IOException {

        if (type == null) {
            throw new IllegalArgumentException("Document type is required.");
        }

        byte[] pdf = validatePdf(file);
        String storageKey = documentStorage.store(pdf);

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) {
                            try {
                                documentStorage.delete(storageKey);
                            } catch (IOException e) {
                                throw new UncheckedIOException(e);
                            }
                        }
                    }
                });

        Document document = new Document(
                file.getOriginalFilename(),
                storageKey,
                (long) pdf.length,
                "application/pdf",
                type
        );

        document.setProfileOwner(profileOwner);

        return documentRepository.saveAndFlush(document);
    }

    @Transactional(rollbackFor = IOException.class)
    public Document uploadProfileDocument(
            Student student,
            MultipartFile file,
            DocumentType type) throws IOException {

        return persistDocument(managedStudent(student), file, type);
    }

    @Transactional(readOnly = true)
    public List<Document> getMyDocuments(Student student) {
        return documentRepository
                .findByProfileOwnerOrderByUploadedAtDesc(
                        managedStudent(student));
    }

    public Document requireOwnedDocument(
            Student student, Long documentId) {

        return documentRepository
                .findByDocumentIdAndProfileOwner(documentId, student)
                .orElseThrow(() ->
                        new NoSuchElementException("Document not found."));
    }

    @Transactional(readOnly = true)
    public Long getCurrentCVId(Student student) {
        Document cv = managedStudent(student).getCV();

        return cv == null ? null : cv.getDocumentId();
    }

    @Transactional
    public void setCurrentCV(Student student, Long documentId) {
        Student currentStudent = managedStudent(student);

        Document document =
                requireOwnedDocument(currentStudent, documentId);

        if (!document.isCV()) {
            throw new IllegalArgumentException("Select a CV.");
        }

        currentStudent.setCurrentCV(document);
    }

    @Transactional
    public void deleteDocument(Student student, Long documentId) {
        Student currentStudent = managedStudent(student);

        Document document =
                requireOwnedDocument(currentStudent, documentId);

        if (document.isAttachedToApplication()) {
            throw new IllegalArgumentException(
                    "This document is attached to an application.");
        }

        Document currentCV = currentStudent.getCV();

        if (currentCV != null &&
                Objects.equals(currentCV.getDocumentId(), documentId)) {

            currentStudent.setCurrentCV(null);
        }

        documentRepository.delete(document);

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        try {
                            documentStorage.delete(document.getStorageKey());
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    }
                });
    }

    public record DocumentContent(String fileName, byte[] pdf) {
    }

    private DocumentContent readPdf(Document document) throws IOException {
        return new DocumentContent(
                document.getFileName(),
                documentStorage.read(document.getStorageKey())
        );
    }

    @Transactional(readOnly = true)
    public DocumentContent viewDocument(
            Student student, Long documentId) throws IOException {

        return readPdf(requireOwnedDocument(
                managedStudent(student), documentId));
    }

    @Transactional(readOnly = true)
    public DocumentContent viewSubmittedDocument(
            User reviewer, Long documentId) throws IOException {

        if (reviewer == null ||
                !applicationControl.canViewSubmittedDocument(
                        reviewer, documentId)) {

            throw new SecurityException("Document access denied.");
        }

        Document document = documentRepository.findById(documentId)
                .orElseThrow(() ->
                        new NoSuchElementException("Document not found."));

        return readPdf(document);
    }

    public byte[] stageApplicationFile(
            MultipartFile file,
            DocumentType type) throws IOException {

        if (type == null) {
            throw new IllegalArgumentException("Document type is required.");
        }

        return validatePdf(file);
    }

    @Transactional(
            propagation = Propagation.MANDATORY,
            rollbackFor = IOException.class)
    public Document storeApplicationDocument(
            MultipartFile file,
            DocumentType type) throws IOException {

        return persistDocument(null, file, type);
    }

    @Transactional(readOnly = true)
    public List<Long> getDocumentsForErasure(Student student) {
        Student currentStudent = managedStudent(student);

        Set<Document> documents = new LinkedHashSet<>(
                documentRepository.findByProfileOwner(currentStudent));

        documents.addAll(
                documentRepository.findDistinctByApplications_Student(
                        currentStudent));

        return documents.stream()
                .map(Document::getDocumentId)
                .distinct()
                .toList();
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            rollbackFor = IOException.class)
    public void eraseStudentDocuments(
            Student student,
            List<Long> documentIds) throws IOException {

        Student currentStudent = managedStudent(student);

        List<Document> documents =
                documentRepository.findAllById(documentIds);

        for (Document document : documents) {
            Student owner = document.getProfileOwner();

            if (owner != null &&
                    !Objects.equals(owner.getUserId(),
                            currentStudent.getUserId())) {
                throw new SecurityException("Document access denied.");
            }

            if (document.isAttachedToApplication()) {
                throw new IllegalStateException(
                        "Submitted documents must be detached first.");
            }
        }

        currentStudent.setCurrentCV(null);

        for (Document document : documents) {
            documentStorage.delete(document.getStorageKey());
        }

        documentRepository.deleteAll(documents);
        documentRepository.flush();
    }
}