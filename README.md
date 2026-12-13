# Internship Management System

IMS is a student-built application for managing internship offers, applications and placements.

## Build and run

Use JDK 25 and the Maven wrapper. Start PostgreSQL and set `DB_URL`, `DB_USERNAME`
and `DB_PASSWORD` in your shell or IntelliJ run configuration. Use the team's
development database. Maven needs these variables for the application integration tests.

From PowerShell in the project root:

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
.\mvnw.cmd spring-boot:run
```

On macOS or Linux use `./mvnw` in place of `.\mvnw.cmd`. In IntelliJ you can
also run `ImsApplication.main()`. Open [the homepage](http://localhost:8080/)
and click **Test connection** to display the response from Spring Boot.

## Enable account erasure

1. With the base IMS schema already installed, apply [account-erasure.sql](src/main/resources/db/account-erasure.sql)
   to the same PostgreSQL database and schema the application uses. Obtain approval
   before applying it on shared Neon. The script creates `account_erasures` with a UUID
   primary key referencing `ims_users.user_id` and JSONB arrays for storage keys and
   recipient IDs. It also adds `recipient_ids` to older installations of the table.
   Spring Boot packages this script without running it on startup.

   With a PostgreSQL connection URI for the authorized migration role in `IMS_SCHEMA_DATABASE_URL`, run:

   ```powershell
   psql --dbname $env:IMS_SCHEMA_DATABASE_URL --single-transaction --set=ON_ERROR_STOP=1 --file src/main/resources/db/account-erasure.sql
   ```

   If the application uses a separate database role, it needs `SELECT`, `INSERT`
   and `DELETE` on `account_erasures` in addition to its existing IMS permissions.
2. Keep `DB_DDL_AUTO=none`. Set `IMS_ACCOUNTS_ERASURE_ENABLED=true` in the same
   shell or IntelliJ run configuration as the usual `DB_URL`, `DB_USERNAME` and
   `DB_PASSWORD`, then start or restart IMS. The equivalent Spring property is
   `ims.accounts.erasure-enabled=true`.
3. The flag also starts the existing scheduled worker. It waits 60 seconds before
   its first run and between completed runs. Set `IMS_ACCOUNTS_ERASURE_DELAY` in
   milliseconds only to change that interval. The worker uses the existing
   `ims.documents.storage-dir` and needs write access to the same persistent
   directory used for document uploads. The default is `.ims/documents` under the
   running user's home directory.

See the [SD20 REST API contract](docs/SD20_REST_API.md) for frontend integration.

## Project layout

Spring Boot serves HTML, CSS, vanilla JavaScript and REST APIs from one origin.
Spring Data JPA and PostgreSQL handle persistence. Maven builds the application
and packages the static resources in the executable JAR.

- `src/main/resources/static/index.html` is the homepage.
- `static/accounts/`, `applications/`, `documents/`, `internships/`, `notifications/`,
  `offers/` and `organizations/` contain the feature pages, all under the same static root.
- `static/css/style.css` contains the styles. `static/js/main.js` connects the test
  button to Java. Each feature has its own file under `static/js/`.
- `static/frontend/` contains the team's earlier linked-page walkthrough.
- Java controllers, controls, repositories and entities stay in their existing
  packages under `src/main/java/Internship/Management/System/`.

## Connect a page to Java

`HomeController` defines the existing `GET /api/message` endpoint. A client can
request plain text or a JSON object with a `message` field. The homepage requests JSON:

```javascript
const response = await fetch("/api/message", {
    headers: { Accept: "application/json" }
});
if (!response.ok) throw new Error("Request failed");
const data = await response.json();
document.getElementById("message").textContent = data.message;
```

The complete click handler in `main.js` also handles network, HTTP and decoding
errors. An HTML file under `static/offers/list.html` is served at `/offers/list.html`.

When a feature's business operation is ready, annotate its existing controller
with `@RestController` and its prefix with `@RequestMapping`. Add an explicit
method mapping such as `@GetMapping` for a list or `@PostMapping` with
`@RequestBody` for a submission. Call the owning Java control, enforce the
operation's authorization and validation, and return only the fields the screen
needs. In the corresponding feature script, fetch the same path, check
`response.ok`, then render the returned JSON using DOM methods such as `textContent`.

| Feature | Reserved production prefix |
| --- | --- |
| Accounts | `/api/accounts` |
| Login | `/api/auth` |
| Registration | `/api/registration` |
| Profiles | `/api/profile` |
| Applications | `/api/applications` |
| Documents | `/api/documents` |
| Internships | `/api/internships` |
| Notifications | `/api/notifications` |
| Offers | `/api/offers` |
| Organizations | `/api/organizations` |

To try the screens with fictional records, open **Open role preview** on the
homepage or go to `/applications/list.html?state=populated`. Use **Page state**
to switch between sample records, an empty page and error states. The mock
preview uses the bundled fixtures when the test endpoint is unavailable, so it
works with either the main app or the `preview.F1Preview` launcher. Mock
actions do not save records.
