# M2 Application Management

The implementation follows the Application Management allocation and handoff on pages 4 and 8 of the implementation repartition, SD14–SD17 in the sequence diagram, and the class diagram's submission and state sections. The active web entry points are the existing static application pages and the Spring MVC JSON API. The labeled mock preview uses the same fictional data in a browser-only preview and in the F1 test launcher.

| Workflow | HTTP contract |
| --- | --- |
| List | `GET /api/applications` returns the signed-in user's list. Students can add `acceptedOnly=true`. Recruiters receive assigned-offer applications and university administrators receive their university's student-confirmed queue. |
| Submission form | `GET /api/applications/form?offerId=…` returns an eligible offer, saved documents and the current CV selection. |
| Submit | `POST /api/applications` receives multipart form data. Use `offerId`, exactly one of `cvId` or `cvFile`, exactly one of `coverLetterId` or `coverLetterFile`, optional repeated `documentIds` and `supportingFiles`, and optional `motivation`. Success returns `201` with `id`. |
| Detail and files | `GET /api/applications/{id}` returns an authorized view. `GET /api/applications/{id}/documents/{documentId}` downloads an attached PDF after application authorization. |
| Recruiter and university decisions | `POST /api/applications/{id}/decision` receives JSON `decision` and optional `reason`. Recruiter values are `ACCEPT` and `REJECT`. University values are `APPROVE` and `REJECT`. University rejection requires a nonblank reason. |
| Student transitions | `POST /api/applications/{id}/confirm` and `POST /api/applications/{id}/withdraw`. Successful transitions return `204`. |

## Owner handoffs

Expose owner adapters as Spring beans implementing the interfaces in `ApplicationPorts`. A missing adapter produces a service-unavailable response when its operation is needed. The application stores external record IDs until the entity owners' mappings are available.

- **M1, with M3 for university lookup.** Resolve the trusted servlet principal to the current account. Supply the account's active status, university ID and profile fields, plus the incumbent check. The university decision checks and locks the incumbent assignment within its transaction. The application browser client can send the usual `XSRF-TOKEN` cookie value as `X-XSRF-TOKEN` once the session's CSRF integration is wired. Set the Spring multipart limits to permit 5 MB per file and a request large enough for multiple PDFs.
- **M3.** Supply authorized saved-document metadata, the current CV ID, PDF validation and private storage. Saved-document lookup during submission must protect the selected file from concurrent removal or replacement. Store new uploads against the application ID only after all four checks pass, and clean them up if the application transaction rolls back. Application downloads use a resource provided by M3 after attachment and application authorization.
- **M4.** Supply current offer dates, status and recruiter assignment. The mutation lookup must lock the offer in the application's database transaction. Offer archiving and date edits can consult `IApplicationManagement` for unresolved applications and reservations. Align the offer-to-application ORM relationship with the shared offer ID when merging M4's offer entity.
- **M5.** Supply non-cancelled internship overlap checks and create the internship from `ApprovedApplication` in the same database transaction, enforcing one internship per application ID. Persist notifications or enqueue them in that transaction and deliver them after commit.

M1, M3 and M4 can call `IApplicationManagement` for their coordinated cleanup or archiving. Apply the application schema in an isolated integration database using the team's schema setup. The project defaults to disabling schema generation.

## Verification scenarios

1. Submit with eligible saved or uploaded PDFs and verify that the pending application appears. Try a closed offer, an unwithdrawn prior application and a missing cover letter. Withdraw an unresolved application and submit again while the offer stays open.
2. Accept as the assigned recruiter and refuse a second decision. Confirm as the owning student, checking both a conflicting reservation and a non-cancelled internship. Withdraw an accepted or confirmed application and verify that only its surviving prior accepter receives the withdrawal notice.
3. Approve as the current administrator of the application’s university. Verify exactly one internship with the reserved dates. Repeat the approval and verify it is refused. Try university rejection with and without a reason, and verify that rejection releases the period without creating an internship.
