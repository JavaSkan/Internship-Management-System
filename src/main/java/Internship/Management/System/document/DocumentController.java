package Internship.Management.System.document;

import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.User;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import java.security.Principal;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.NoSuchElementException;
import java.util.List;
import java.util.Objects;

@Controller
@RequestMapping("/documents")
public class DocumentController {

    private final DocumentControl documentControl;
    private final AccountRegistry accountRegistry;

    public DocumentController(
            DocumentControl documentControl,
            AccountRegistry accountRegistry) {

        this.documentControl = documentControl;
        this.accountRegistry = accountRegistry;
    }

    private User requireUser(Principal principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        return accountRegistry.requireUser(principal);
    }

    private Student requireStudent(Principal principal) {
        User user = requireUser(principal);

        if (!(user instanceof Student student)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        return student;
    }

    public record SavedDocument(Long id, String fileName, DocumentType type, boolean currentCv, boolean canDelete) { }

    @GetMapping(produces = MediaType.TEXT_HTML_VALUE)
    public String showDocuments() {
        return "redirect:/documents/list.html";
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<SavedDocument> documents(Principal principal) {
        Student student = requireStudent(principal);
        Long current = documentControl.getCurrentCVId(student);
        return documentControl.getMyDocuments(student).stream()
                .map(file -> new SavedDocument(file.getDocumentId(), file.getFileName(), file.getType(),
                        Objects.equals(file.getDocumentId(), current), !documentControl.isAttached(file.getDocumentId())))
                .toList();
    }

    @PostMapping("/upload")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void upload(@RequestParam MultipartFile file, @RequestParam DocumentType type, Principal principal) throws IOException {
        documentControl.uploadProfileDocument(requireStudent(principal), file, type);
    }

    @PostMapping("/{id}/select-cv")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void selectCV(@PathVariable Long id, Principal principal) {
        documentControl.setCurrentCV(requireStudent(principal), id);
    }

    @PostMapping("/{id}/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDocument(@PathVariable Long id, Principal principal) {
        documentControl.deleteDocument(requireStudent(principal), id);
    }

    @ExceptionHandler({IllegalArgumentException.class, NoSuchElementException.class, IOException.class, SecurityException.class})
    ResponseEntity<ProblemDetail> documentError(Exception failure) {
        HttpStatus status = switch (failure) {
            case NoSuchElementException ignored -> HttpStatus.NOT_FOUND;
            case SecurityException ignored -> HttpStatus.FORBIDDEN;
            case IOException ignored -> HttpStatus.SERVICE_UNAVAILABLE;
            default -> HttpStatus.BAD_REQUEST;
        };
        String detail = failure instanceof IOException ? "Private document storage is unavailable." : failure.getMessage();
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
    }

    private ResponseEntity<byte[]> pdfResponse(
            DocumentControl.DocumentContent content) {

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename(
                                        content.fileName(),
                                        StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .cacheControl(CacheControl.noStore())
                .body(content.pdf());
    }

    @GetMapping("/{id}/view")
    public ResponseEntity<byte[]> viewDocument(
            @PathVariable("id") Long id,
            Principal principal) throws IOException {

        try {
            return pdfResponse(documentControl.viewDocument(
                    requireStudent(principal), id));
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/submitted/{id}/view")
    public ResponseEntity<byte[]> viewSubmittedDocument(
            @PathVariable("id") Long id,
            Principal principal) throws IOException {

        try {
            return pdfResponse(documentControl.viewSubmittedDocument(
                    requireUser(principal), id));
        } catch (SecurityException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
