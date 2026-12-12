package Internship.Management.System.document;

import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.User;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.NoSuchElementException;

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

        User user = accountRegistry.findByEmail(principal.getName());

        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        return user;
    }

    private Student requireStudent(Principal principal) {
        User user = requireUser(principal);

        if (!(user instanceof Student student)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        return student;
    }

    @GetMapping
    public String showDocuments(Principal principal, Model model) {
        Student student = requireStudent(principal);

        model.addAttribute(
                "documents", documentControl.getMyDocuments(student));

        model.addAttribute(
                "currentCVId", documentControl.getCurrentCVId(student));

        model.addAttribute("documentTypes", DocumentType.values());

        return "documents/list";
    }

    @PostMapping("/upload")
    public String upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("type") DocumentType type,
            Principal principal,
            RedirectAttributes redirect) throws IOException {

        try {
            documentControl.uploadProfileDocument(
                    requireStudent(principal), file, type);
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/documents";
    }

    @PostMapping("/{id}/select-cv")
    public String selectCV(
            @PathVariable("id") Long id,
            Principal principal,
            RedirectAttributes redirect) {

        try {
            documentControl.setCurrentCV(requireStudent(principal), id);
        } catch (IllegalArgumentException | NoSuchElementException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/documents";
    }

    @PostMapping("/{id}/delete")
    public String deleteDocument(
            @PathVariable("id") Long id,
            Principal principal,
            RedirectAttributes redirect) {

        try {
            documentControl.deleteDocument(requireStudent(principal), id);
        } catch (IllegalArgumentException | NoSuchElementException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/documents";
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