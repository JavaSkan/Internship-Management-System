package Internship.Management.System.document;

import Internship.Management.System.account.Student;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    List<Document> findByProfileOwnerOrderByUploadedAtDesc(
            Student student);

    Optional<Document> findByDocumentIdAndProfileOwner(
            Long documentId, Student student);

    List<Document> findByProfileOwner(Student student);

    List<Document> findDistinctByApplications_Student(Student student);
}