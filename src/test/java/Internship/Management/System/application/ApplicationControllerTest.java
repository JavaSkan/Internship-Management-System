package Internship.Management.System.application;

import Internship.Management.System.application.ApplicationPorts.Account;
import Internship.Management.System.application.submission.SubmissionRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.security.Principal;
import java.util.UUID;

import static Internship.Management.System.account.UserType.STUDENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApplicationControllerTest {
    @Test
    void bindsUploadedAndSavedFilesAndUsesTheServletPrincipalForIdentity() throws Exception {
        ApplicationControl control = mock(ApplicationControl.class);
        Principal principal = () -> "verified-session";
        Account student = new Account(UUID.randomUUID(), STUDENT, true, 2L, "Student");
        when(control.authenticatedAccount(principal)).thenReturn(student);
        when(control.submitApplication(any())).thenReturn(12L);
        var mvc = MockMvcBuilders.standaloneSetup(new ApplicationController(control)).build();

        mvc.perform(multipart("/api/applications")
                        .file(new MockMultipartFile("coverLetterFile", "cover.pdf", "application/pdf", "%PDF-sample".getBytes()))
                        .param("offerId", "3").param("cvId", "4").param("documentIds", "5")
                        .param("studentId", UUID.randomUUID().toString()).principal(principal))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(12));

        var captured = org.mockito.ArgumentCaptor.forClass(SubmissionRequest.class);
        verify(control).submitApplication(captured.capture());
        assertEquals(student, captured.getValue().student());
        assertEquals(4L, captured.getValue().cv().documentId());
        assertEquals("cover.pdf", captured.getValue().coverLetter().upload().getOriginalFilename());
        assertEquals(5L, captured.getValue().additionalFiles().getFirst().documentId());
    }

    @Test
    void unauthenticatedRequestsAreRefusedBeforeLookingUpAnApplication() throws Exception {
        var control = new ApplicationControl(mock(ApplicationRepository.class), java.util.Optional.empty(),
                java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty());
        var mvc = MockMvcBuilders.standaloneSetup(new ApplicationController(control)).build();
        mvc.perform(get("/api/applications/1")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/applications/1/withdraw")).andExpect(status().isUnauthorized());
    }
}
