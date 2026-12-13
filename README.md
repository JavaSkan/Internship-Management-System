<div align="center">

# Internship Management System

**From first application to approved placement, in one workspace for students, companies and universities.**

![Java](https://img.shields.io/badge/Java-25-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)
![JavaScript](https://img.shields.io/badge/Vanilla_JS-F7DF1E?style=for-the-badge&logo=javascript&logoColor=black)

[About](#about) · [Screens](#a-look-inside) · [Features](#features) · [How it works](#how-it-works) · [Architecture](#architecture) · [Team](#team)

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/fullpage_snapshot_localhost_2026-12-13-22-38-23.webp">
  <img alt="IMS landing page with sign-in, registration and an overview of the three user roles" src="docs/images/fullpage_snapshot_localhost_2026-12-13-22-37-46.webp" width="900">
</picture>

[Light theme](docs/images/fullpage_snapshot_localhost_2026-12-13-22-37-46.webp) · [Dark theme](docs/images/fullpage_snapshot_localhost_2026-12-13-22-38-23.webp)

</div>

## About

An internship involves three parties: the student looking for it, the company offering it and the university that has to approve it. **IMS brings all three onto one platform**, so an application can be followed from the first click to the final decision.

Companies publish offers, students apply with their documents, recruiters choose candidates, students confirm, and universities give the final approval. An internship only exists once all three sides have agreed.

Trust is built in from the start. Students and recruiters are verified by an administrator of their own university or company, and each person sees only what their role allows.

### Highlights

- **Three-way approval:** the recruiter, the student and the university each make their own decision.
- **Verified members:** organizations control who acts on their behalf.
- **No double booking:** a student cannot reserve two overlapping internships.
- **Reusable documents:** students keep a private library of CVs, cover letters and supporting files.
- **Stay informed:** followers hear about new offers, and in-app notifications report each decision.
- **Built for change:** administration can be handed over, and accounts can be deleted safely.

## A look inside

### Student dashboard

Students can see which applications were approved or rejected, open their internship details and browse available offers.

<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/fullpage_snapshot_localhost_2026-12-13-22-40-58.webp">
  <img alt="Student dashboard showing an approved Financial Analyst application, a rejected application and three open offers" src="docs/images/fullpage_snapshot_localhost_2026-12-13-22-41-08.webp" width="900">
</picture>

[Light theme](docs/images/fullpage_snapshot_localhost_2026-12-13-22-41-08.webp) · [Dark theme](docs/images/fullpage_snapshot_localhost_2026-12-13-22-40-58.webp)

</div>

| Find an internship offer | Review an application |
| --- | --- |
| [![Internship offers with keyword, location and internship type filters](docs/images/fullpage_snapshot_localhost_2026-12-13-22-41-46.webp)](docs/images/fullpage_snapshot_localhost_2026-12-13-22-41-46.webp) | [![Approved Financial Analyst Intern application with the student's motivation, CV and cover letter](docs/images/fullpage_snapshot_localhost_2026-12-13-22-42-19.webp)](docs/images/fullpage_snapshot_localhost_2026-12-13-22-42-19.webp) |
| Filter open offers by keyword, location or internship type, then select **Apply** on a listing. | Open an application to check its status, read the motivation statement and view the submitted documents. |

## Features

<table>
<tr>
<td width="50%" valign="top">

### Students
- Search offers by keyword, location and type (internship or final-year project)
- Follow companies and see their new offers
- Keep a PDF library and pick a current CV
- Apply, confirm or withdraw, and track each decision

</td>
<td width="50%" valign="top">

### Company recruiters
- Publish, edit, close, reopen and delete offers
- Review applications and their documents
- Accept or reject candidates
- Cancel an internship, with a recorded reason

</td>
</tr>
<tr>
<td width="50%" valign="top">

### Company administrators
- Create and manage the company page
- Verify recruiters
- Reassign offers between recruiters
- Transfer administration or close the organization

</td>
<td width="50%" valign="top">

### University administrators
- Create and manage the university page
- Verify students
- Give final approval to confirmed applications
- Repost offers and hand over administration

</td>
</tr>
</table>

Everyone also gets email verification, profile pictures, password changes, account deletion, and light and dark themes.

## How it works

1. **Join.** Administrators create the university and company pages. Students and recruiters register, verify their email and wait for their organization's approval.
2. **Publish.** A recruiter posts an offer with its type, location and dates. The company's followers are notified.
3. **Apply.** A student applies with a CV, a cover letter and optional supporting files.
4. **Decide.** The recruiter accepts or rejects the application.
5. **Confirm.** The student confirms an acceptance, which reserves the internship dates.
6. **Approve.** The university approves, and the internship is created. A rejection must include a reason.

```mermaid
stateDiagram-v2
    direction LR
    [*] --> PENDING : Student applies
    PENDING --> ACCEPTED : Recruiter accepts
    PENDING --> REJECTED : Recruiter rejects
    ACCEPTED --> STUDENT_CONFIRMED : Student confirms
    STUDENT_CONFIRMED --> APPROVED : University approves
    STUDENT_CONFIRMED --> UNIVERSITY_REJECTED : University rejects
    APPROVED --> [*] : Internship created
```

Until a final decision, the student can withdraw the application, and archiving the offer cancels it.

## Architecture

One Spring Boot application serves both the web pages and the JSON API. The frontend is plain HTML, CSS and JavaScript, with no build step.

```mermaid
flowchart LR
    UI["Browser<br/>HTML, CSS, vanilla JS"] -->|"JSON, session cookie, CSRF token"| SEC

    subgraph APP["Spring Boot application"]
        SEC["Spring Security"] --> WEB["Controllers"]
        WEB --> CTRL["Controls<br/>business rules"]
        CTRL --> REPO["Spring Data repositories"]
    end

    REPO --> DB[("PostgreSQL")]
    CTRL --> FILES[("Private PDF storage")]
    CTRL --> MAIL["SMTP server"]
```

### Design patterns

| Pattern | Where | Why |
| --- | --- | --- |
| **State** | `application/state/` | Each application status allows only its own transitions |
| **Chain of Responsibility** | `application/submission/` | Student, offer, prior application and file checks run in order |
| **Observer** | `offer/OfferObserver` | Followers are notified when a company publishes an offer |
| **Factory Method** | `account/Administrator` | Each administrator type creates its own kind of organization |

### Security

- Deny-by-default access rules based on role and access level
- Session authentication with CSRF protection and BCrypt password hashing
- Single-use email verification links that expire after 24 hours
- Uploaded documents stored outside the web root and served only after authorization

<details>
<summary><b>Project structure</b></summary>

```text
.
├── docs/                      # Module notes and API contracts
│   └── images/                # README screenshots
├── src/main/java/Internship/Management/System/
│   ├── account/               # Users, registration, login, security, profiles
│   ├── application/           # Applications, states, submission checks
│   ├── document/              # PDF upload and private storage
│   ├── internship/            # Placements and cancellation
│   ├── notification/          # In-app notifications
│   ├── offer/                 # Offers, browsing, following
│   └── organization/          # Companies, universities, verification, succession
├── src/main/resources/
│   ├── db/                    # SQL scripts
│   ├── static/                # HTML pages, CSS and JavaScript
│   └── application.properties
├── src/test/java/             # JUnit tests
└── pom.xml
```

</details>

## API overview

State-changing requests need the `XSRF-TOKEN` cookie value in the `X-XSRF-TOKEN` header. `GET /api/auth/csrf` issues the cookie.

<details>
<summary><b>Authentication, registration and profile</b></summary>

<br>

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/auth/login` | Sign in (form fields `username`, `password`) |
| `POST` | `/api/auth/logout` | Sign out |
| `GET` | `/api/auth/me` | Current account |
| `POST` | `/api/registration` | Register |
| `GET` `POST` | `/api/registration/verify` | Verify an email link |
| `POST` | `/api/registration/resend` | Send a new link |
| `GET` `POST` | `/api/profile` | Read or update the profile |
| `POST` | `/api/profile/password` | Change password |
| `GET` `POST` | `/api/profile/picture` | Read or upload the picture |
| `POST` | `/api/accounts/me/delete` | Delete the account |

</details>

<details>
<summary><b>Offers, following and reposts</b></summary>

<br>

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/offers` | Browse offers (`?page=` for 10 per page) |
| `GET` | `/api/offers/{id}` | Offer details |
| `POST` | `/api/offers` | Publish an offer |
| `POST` | `/api/offers/{id}/edit` · `close` · `reopen` · `delete` | Manage an offer |
| `GET` `POST` | `/api/offers/reassign` | Reassign offers |
| `GET` | `/companies/following` | Followed companies |
| `POST` | `/companies/{id}/follow` · `unfollow` | Follow or unfollow |
| `POST` | `/universities/{id}/reposts` | Repost an offer |

</details>

<details>
<summary><b>Applications, internships and documents</b></summary>

<br>

| Method | Path | Description |
| --- | --- | --- |
| `GET` `POST` | `/api/applications` | List or submit (multipart) |
| `GET` | `/api/applications/form?offerId=` | Submission form data |
| `GET` | `/api/applications/{id}` | Application details |
| `POST` | `/api/applications/{id}/decision` | Recruiter or university decision |
| `POST` | `/api/applications/{id}/confirm` · `withdraw` | Student actions |
| `GET` | `/api/internships` · `/api/internships/{id}` | List or view internships |
| `POST` | `/api/internships/{id}/cancel` | Cancel with a reason |
| `GET` | `/documents` | My documents |
| `POST` | `/documents/upload` | Upload a PDF |
| `POST` | `/documents/{id}/select-cv` · `delete` | Set current CV or delete |

</details>

<details>
<summary><b>Organizations and notifications</b></summary>

<br>

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/organizations/data` | Organization page data |
| `POST` | `/organizations/create` · `edit` · `delete` | Manage the organization |
| `GET` | `/organizations/members` · `member-requests` | Members and pending requests |
| `GET` | `/organizations/successors` | Succession candidates |
| `GET` | `/api/institutional-verification/requests` | Verification queue |
| `POST` | `/api/institutional-verification/requests/{userId}/decision` | Approve or reject a member |
| `GET` | `/notifications/data` | My notifications |
| `POST` | `/notifications/{id}/delete` | Delete a notification |

</details>

Further reading: [accounts](docs/M1_CONTEXT.md) · [application management](docs/M2_APPLICATION_MANAGEMENT.md) · [internship management](docs/M5_INTERNSHIP_MANAGEMENT.md) · [account deletion API](docs/SD20_REST_API.md)

## Team

Built as a Software Design and Architecture course project by:

**Aymen Abdelmoumen** · **[Skander Sfar Gandoura](https://github.com/JavaSkan)** · **Melik Bibi** · **Mohamed Aziz Ayouni** · **Sara Hamdaoui**
