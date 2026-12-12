package Internship.Management.System.account.registration;
import Internship.Management.System.account.UserType;
import java.util.UUID;
/** Minimal notification details; no password, bearer value or applicant files. */
public record RequestSubmitted(UUID requestId, UUID applicantId, UserType accountType, Long organizationId) { }
