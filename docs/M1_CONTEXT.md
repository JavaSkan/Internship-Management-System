# M1 development context

Updated 2026-12-11; repository snapshot: `feature/registration-verification`, HEAD `f4fac2a`. **Official** below means the supplied team plan/UML; **assumption** means a proposed implementation choice. User instructions take precedence: M2 owns all frontend; M1 may add minimal necessary shared definitions; unfinished cross-module operations may throw `UnsupportedOperationException`. The initial context task was documentation-only; the subsequent user request authorizes SD01 implementation, starting with UserType, RegistrationData and RegistrationContext.

## Responsibilities and priorities

The official allocation [R, pp. 1–3, 8] assigns **M1 accounts/security, not offer management**. M1 owns the entire User hierarchy, AccountRegistry, registration/email verification/login, institutional verification, administration transfer, account controls, SecurityConfig, Maven/global configuration and email adapter, plus their Java MVC controllers. File location does not override ownership: InstitutionalVerificationControl and succession classes are under `organization/` but belong to M1.

| Priority / backlog rank | M1 deliverable | Source |
| --- | --- | --- |
| P1 / 01–03 | Registration, single-use email verification/resend, login and access levels | SD01–SD03 |
| P1 / 05 | Decide institutional verification in the administrator's organization | SD05 |
| P2 / 17 | Credential change behind M5's profile workflow | SD07 |
| P3 / 23–24 | Administration transfer and coordinated account deletion | SD06, SD20 |

M1 also implements the Factory Method creators in Administrator/CompanyAdmin/UniversityAdmin (M3 owns organization products/workflow), and Student's `onOfferPublished(offer)` participant (M5 owns OfferObserver/notifications). [R, p. 8; C, Factory Method/Workflows]

Other owners: **M2** all Thymeleaf/templates/static frontend plus applications, submission checks and states; **M3** organizations/documents/private PDFs/organization closure; **M4** offers, filtering, reassignment and publication trigger; **M5** internships, profiles, following, reposts and notifications. Each backend owner supplies their Java MVC endpoints, fields, view names and model attributes to M2. [R, pp. 4–8]

**Recommended implementation order (assumption):** establish shared account IDs/enums/contracts and configuration; implement P1 in the order above using seeded organizations and a local mail inbox; then P2 and P3. Agree shared routes, DTOs, repository ownership and transaction boundaries before integration. Do not implement another owner's full module to unblock M1.

## Official account contract and sequence rules

[C, Accounts and access] defines User with `userId: UUID`, `firstName/lastName/email/passwordHash/phoneNumber: String`, `accountStatus: AccountStatus`, `createdAt: LocalDateTime`, `emailVerified: Boolean`. Student and CompanyRecruiter extend User; abstract Administrator extends User; CompanyAdmin and UniversityAdmin extend Administrator.

Shared enum values: `UserType={STUDENT, COMPANY_RECRUITER, COMPANY_ADMIN, UNIVERSITY_ADMIN}`; `AccountStatus={PENDING, ACTIVE, REJECTED}`; `AccessLevel={FULL_ROLE_ACCESS, RESTRICTED, ORGANIZATION_CREATION, ADMINISTRATION}`; `TokenValidity={VALID, EXPIRED, INVALID, USED}`; `SuccessionStatus={PENDING, ACCEPTED, REJECTED}`. Session has UUID `sessionId/userId` and `access: AccessLevel`. One PendingRegistration has `0..*` tokens; each token belongs to exactly one registration. Tokens store a digest, expiry and optional consumption time.

- **SD01 registration:** validate required email/password/role fields and reject duplicate registered emails. Students select a university; recruiters select a company. CompanyAdmin registers for a new company; UniversityAdmin selects new university or existing-university succession. Store pending form data and password hash, resolve concrete type, issue/send verification link; delivery failure offers retry/resend. Account creation occurs in SD02, organization creation in SD04. Student/recruiter and existing-university candidates start PENDING; new admins have no organization/admin permissions yet.
- **SD02 verification/resend:** reject missing token/registration, expired/invalid/used tokens, or already registered email. A valid single-use link creates the concrete account with `emailVerified=true`, consumes the token once and records institutional review (ordinary Student/HR) or succession (existing-university admin candidate), notifying the responsible admin. New-organization admins need neither request. Links expire after **24 hours**. Resend requires a pending registration and unregistered email, invalidates previous tokens and issues a new 24-hour link. No session or CV is created/required here.
- **SD03 access:** validate input, find account, verify password, derive access from role/institutional status/organization/succession, then create session. ACTIVE Student/HR gets full role access; pending/rejected institutional users or successor candidates get restricted access; new admin without organization gets organization-creation access; active incumbent admin gets administration access. Failed login creates no session. Email-verified students awaiting approval may browse open offers/follow companies, but only ACTIVE students submit. [C, Workflows]
- **SD05 institutional decisions:** only the current admin can decide still-pending students/recruiters in their own organization. Accept sets ACTIVE; reject sets REJECTED; notify `VERIFICATION_DECIDED`. Empty lists are valid; stale or cross-organization requests are refused.
- **SD07 password:** M5's profile workflow calls M1's credential operation. Verify current password and validate new/confirmation before storing the new hash; invalid input leaves credentials intact. Password recovery is future work. Exact password complexity is unspecified.
- **SD06 transfer:** require an active incumbent and eligible same-organization successor. Company transfer selects verified HR; cancellation changes nothing. University transfer accepts/rejects a pending candidate's SuccessionRequest; pending candidates never occupy currentAdministrator, other requests stay pending, and rejected candidates may reapply. Rejection notifies `SUCCESSION_REJECTED`. Company promotion retains userId, unique email, profile and notifications; replace recruiter with CompanyAdmin, remove recruiter membership, unassign offers, clear incompatible originalAuthor links and revoke promoted-user sessions. Assign successor, erase outgoing admin and revoke their sessions **atomically**, rolling back on failure. Send `TRANSFER_COMPLETED` only after commit; terminate incumbent session.
- **SD20 deletion:** user may delete self; CompanyAdmin may delete own recruiters; UniversityAdmin may delete own students. Apply identical eligibility checks: reject unauthorized requests, incumbent admin without completed succession, or a student with an ongoing internship (assigned HR must resolve via SD18). Withdraw departing student's unresolved applications/release reservations; cancel future approved internships while leaving applications APPROVED. Unassign departing HR's offers/clear author data; erase student follows/files, detach submitted files and clear currentCV. Revoke file access, purge PDF bytes/metadata, scrub personal text/notifications/identifying references and revoke all sessions. Destroy account only after cleanup acknowledgments; pending erasure retries must be idempotent. Retain only anonymous integrity references; notify surviving HR/university recipients with safe details.
- **SD21 collaboration:** M3 owns closure, restricted to the current own-organization admin and blocked by ongoing affected internships before mutation. Cancel future internships, archive referenced company offers/delete unreferenced offers, remove follows/reposts, withdraw departing students' unresolved applications, detach deleted organization references, and call M1's shared erasure for members/admin. Notify surviving recipients after commit. Whole-organization closure is a separate workflow from individual-admin deletion.
- **Observer / SD08:** M4 publishes; M3's Company calls each current follower once; M1's Student callback invokes M5's notification path with `OFFER_PUBLISHED`. Rejected publication creates no notification.

## Exact offer contract (M4-owned dependency)

[C, Domain model, `InternshipOffer-section-0`] declares these private attributes; only originalAuthor explicitly has optional multiplicity:

| Attribute | UML type |
| --- | --- |
| offerId | Long |
| title, description, requirements, location | String (each) |
| internshipType | InternshipType: INTERNSHIP, PFE |
| startDate, endDate | LocalDate (each) |
| publishedAt | LocalDateTime |
| status | OfferStatus: OPEN, CLOSED, ARCHIVED |
| originalAuthor | CompanyRecruiter [0..1] |

[C, Domain model] associations, with both ends stated explicitly:

| Association / diagram edge | Cardinality and meaning |
| --- | --- |
| Company publishes offer / `as3` | Company has 0..* offers; offer has 0..1 company. A live offer requires a live company; optionality supports erased historical parties. |
| Recruiter is responsible for offer / `responsible` | Recruiter has 0..* assigned offers; offer has 0..1 responsible recruiter. Assignment is distinct from originalAuthor. |
| Offer receives application / `as7` | Offer receives 0..* applications; each application retains exactly 1 offer. |
| University reposts offer / `repost` | University has 0..* reposted offers; offer has 0..* reposting universities. |
| originalAuthor attribute | Offer has 0..1 original author; no inverse multiplicity is specified for this attribute. |

Relevant operations: `editOfferDetails(changes): void`, `close/reopen/archive/publish/delete(): void`, `isOpen(): boolean`, `getApplications(): List<Application>`, `reassignTo(targetHR: CompanyRecruiter): void`. Control operations include `publishOffer(details)`, `manageOffer(offer, action, changes)`, `searchOpenOffers(keyword, filters)`, `getAssignedOffers(recruiter)`, `getReassignmentOptions()`, `reassignOffers(offerIds, targetHR)`; UML does not fully type these payloads/results.

Official offer rules [S, SD08–SD10, SD19; C, Workflows]:
- Publish only for active company HR with complete fields, start >= today and end > start; notify current subscribers once on successful publication.
- Only assigned active HR manages an offer/reviews applicants and files; other HR may view public postings. Freeze date edits while any STUDENT_CONFIRMED reservation exists; other valid edits remain allowed. Close OPEN; reopen CLOSED. Search/browse/filter returns matching OPEN offers, including an empty result.
- Delete physically only when unreferenced; otherwise archive, remove public content/listings/reposts, cancel unresolved applications and release dates. Preserve approved records and permitted non-identifying snapshots; notify affected surviving students after commit.
- Only own-company CompanyAdmin reassigns one/several/all eligible offers. Validate the whole batch and active verified same-company target, different from every selected current assignee, before atomic mutation; refusal changes none. Notify target `OFFERS_REASSIGNED`. Unassigned offers grant no HR-only permissions, including intern management, until reassigned.

**Implementation assumptions still to settle:** Java association field names, JPA owning sides/cascades/inheritance, generated ID strategy, schema mappings, DTO/filter fields, HTTP routes and exception/result types. UML optional historical links must not weaken live-workflow guards. No DRAFT status or additional offer fields are specified.

## Cross-module contracts

[B, collaboration panels C01–C02] Authentication requires IUserManagement, IOrganizationManagement, INotificationManagement and email service; User Management requires IAuthentication plus organization, offer, application, internship, document and notification management. These are logical contracts, not mandatory reciprocal Spring injections.

| Owner / interface | M1 collaboration and UML operation names |
| --- | --- |
| M1 / IAuthentication, IUserManagement | AccountRegistry lookup/creation, `revokeSessions(account)`, role/access context; `RegistrationControl.register`, `VerificationControl.verifyEmail/resendVerificationEmail`, `LoginControl.login`, `AccountControl.checkDeletionEligibility/prepareAccountDeletion`. M5 needs M1's password-change operation. |
| M3 / IOrganizationManagement | OrganizationDirectory `listUniversities/listCompanies/listOrganizations(type)`, company/university lookup, `getVerifiedRecruiters/getPendingCandidates`, `assignAdministrator(successor)`; M1's creators return M3's Company/University. M3 closure calls M1 erasure. |
| M4 / IOfferManagement | Unassign offers and clear incompatible author references on promotion/deletion; coordinate closure archival. Offer IDs are Long; account IDs are UUID. |
| M2 / IApplicationManagement | Withdraw unresolved departing-student applications, release reservations, detach files and scrub identity-bearing references. |
| M5 / IInternshipManagement, INotificationManagement | Ongoing/future internship checks and cancellation; `cancelFutureInternshipsForAccountDeletion(account)`; `notifyUser(recipient,event,details)` and Student observer callback. M5 owns ProfileControl and OfferObserver. |
| M3 / IDocumentManagement, storage | Revoke access, clear currentCV/attachments and purge private PDF bytes + metadata; acknowledge cleanup/retry before final account erasure. |
| M1 email adapter / IEmailService | `sendVerificationEmail(email, link): DeliveryResult`; SMTP via Spring Boot Mail. |

Interface names/operations above are official model contracts, **not existing Java declarations**. Agree typed parameters/results, safe event payloads, routes/view models, retry handling and transactional boundaries with owners. Minimal shared definitions may be added when necessary; unfinished calls may explicitly throw `UnsupportedOperationException` (user authorization). Never mark a cleanup/transfer successful when a required collaborator is unsupported.

## Current implementation and blockers

Verified at this snapshot:
- Spring Boot entry point and HomeController (`GET /`, `message`, `index`) exist. The initial scaffold had 84 empty domain files. Implemented originals: UserType, PendingRegistration, PendingRegistrationRepository, TokenValidity, VerificationToken and VerificationTokenRepository. RegistrationData and RegistrationContext were added; the other 78 original domain files remain empty.
- **SD01 implementation choices:** RegistrationData is an immutable transient record containing userType, common User input (including plaintext password), Student academic fields and registrationContext. Its string representation redacts input. RegistrationContext is an immutable `(OrganizationMode, Long organizationId)` record: NEW_ORGANIZATION requires no ID, EXISTING_ORGANIZATION requires an ID. Organization lookup, role/context compatibility, required-field validation, duplicate-email checks and password hashing belong to the still-unimplemented RegistrationControl. Never persist RegistrationData directly. These payload layouts and nested OrganizationMode names are assumptions, not expanded UML definitions.
- The three definitions compile successfully with `javac 25.0.1`; `git diff --check` passes. Full Maven/application tests were not run for this definitions-only change.
- **Pending persistence choices:** PendingRegistration is a JPA entity in `pending_registrations`, keyed by email (String). It persists passwordHash, string-valued concreteType, flattened common/student fields and organization mode/ID. `getRoleFields()` reconstructs RegistrationData with a null password; `getOrganizationContext()` reconstructs the record. Constructor accepts validated input plus a separately computed hash; no raw password is retained. Repository extends `JpaRepository<PendingRegistration, String>` with `findByEmail` and `existsByEmail`. Registered-account uniqueness still belongs to AccountRegistry/control; a pending row is not an account. Table/key/column choices are assumptions, not prescribed UML mappings.
- **Token implementation:** VerificationToken persists tokenDigest (String primary key), expiresAt/optional consumedAt (UTC Instant), a required lazy ManyToOne to PendingRegistration and an optimistic-lock version. PendingRegistration has a lazy OneToMany with cascade ALL/orphan removal. Token construction attaches both ends; `invalidatePreviousTokens()` now invalidates every attached token. Resend must invalidate old tokens before constructing the replacement, inside a transaction with a managed registration. Repository extends `JpaRepository<VerificationToken, String>` with `findByTokenDigest`; callers must hash the link before lookup. Secure token generation/hashing and verification/resend controls remain unimplemented.
- **Token assumptions:** UML DateTime maps to Instant; duration constant is 24 hours, and exact expiry counts as EXPIRED. Non-null consumedAt reports USED even after expiry; resend invalidation and successful consumption share this timestamp, preserving the first invalidation time. INVALID represents malformed entity state (or a missing link at the future control boundary). Clock overloads enable deterministic checks. The digest key, timestamps, cascades and version field are persistence choices. Optimistic locking must be observed in the future account-creation/consumption transaction; concurrent resends also need registration-level serialization. Domain validity checks alone do not guarantee atomic single-use behavior.
- Seven original test files remain empty; the smoke test plus PendingRegistrationTest and VerificationTokenTest have content. Eight focused checks passed by direct invocation with JUnit assertions, including expiry boundaries, permanent/idempotent invalidation, all-old-links invalidation and a valid replacement. Full Maven tests remain blocked by wrapper startup and offline parent resolution. Cached-JAR compilation produced the test classes but emitted a JDK AccessDeniedException while closing JARs; extracted-classpath compilation could not resolve dependencies. No clean full build, database round-trip or repository/concurrency integration test is claimed.
- [T] recommends Spring Boot/MVC, Thymeleaf, Bootstrap 5, **Spring Security**, JPA/Hibernate, PostgreSQL/JDBC and Boot Mail. [R] adopts these and requires IntelliJ, shared-build JDK, Maven/wrapper, Git/GitHub and isolated development databases.
- Actual [pom.xml](../pom.xml): Java **25**, Spring Boot **4.2.0**, JPA/mail/Thymeleaf/validation/WebMVC/PostgreSQL; **Spring Security dependency is absent** and SecurityConfig is empty. Wrapper declares Maven **3.10.2**. Exact versions come from the checkout, not the stack recommendation.
- [application.properties](../src/main/resources/application.properties) needs `DB_URL/DB_USERNAME/DB_PASSWORD`; `DB_DDL_AUTO` defaults to `none`. Database/schema, SMTP, environment and toolchain readiness are unverified. Do not record secrets here.
- Blockers: no implemented shared contracts/dependent modules, persistence/security/mail wiring or behavioral tests. Resolve transaction rollback versus external PDF purge/retry and post-commit notification delivery; precise storage location/SMTP provider are provisional in [B]. Official sources are now available; their absence is no longer a blocker.

Resume by rechecking branch/status and actual files, then implement M1 P1 contracts and manual checks [R, pp. 3, 9]: valid/duplicate registration; token expiry/use/replacement; role-appropriate login and denied routes; own-organization verification. Follow with password rejection/success, atomic transfer rollback/session revocation and deletion eligibility/cleanup retry. Keep frontend with M2 and other backend ownership intact.

## Source references

All supplied from the [project Drive folder](https://drive.google.com/drive/folders/1pE20v5qYJOkaHJVAxrQJ4T5K95rM9sm5); retrieved 2026-12-11. Use diagram page IDs/names to locate rules.

- **[R]** [IMS-Implementation-Repartition.pdf](https://drive.google.com/file/d/1vM6XFYBKQRrNu2giYGIEjZOTiYybNkWt/view), pp. 1–3 M1/priorities, 4–7 other owners, 8 contracts/patterns, 9 manual checks (modified Dec 11).
- **[C]** [Class Diagram.drawio](https://drive.google.com/file/d/14VCV8VRjKICTXVD3xcsWz0MKEWJkorZv/view): `domain` / Domain model; `accounts` / Accounts and access; `workflow` / Application and offer workflows; `factory` / Factory Method (modified Dec 9).
- **[S]** [Sequence Diagram.drawio](https://drive.google.com/file/d/1wZAs_QVLa-W7gRwkp6Hn3DEuWzeDUR0-/view): `SD01-register`, `SD02-verify-email`, `SD03`, `SD05`, `SD06`, `SD07`; integration `ims-sd08`, `ims-sd09`, `ims-sd10`, `ims-sd19`, `ims-sd20`, `ims-sd21` (modified Dec 9).
- **[B]** [Component Diagram.drawio](https://drive.google.com/file/d/1uFVBjThxWLevEeYrNmnfiieG70xu8Gx7/view): 01 Four-layer component view; 02 Business collaborations A (C01–C04); 03 Business collaborations B (C05–C08).
- **[T]** [IMS-Technology-Stack.docx](https://docs.google.com/document/d/1o65wLGx_Ar2WkrDOY1aM3hAbT1n_m853/edit): technology/purpose/justification table.
