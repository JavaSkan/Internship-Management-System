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

The feature controllers currently have no business implementations. Their
screens display empty states and explain when an action is pending. Sample
records belong to the test source set. To exercise a populated or error state,
run the test launcher `preview.F1Preview` and open, for example,
`/applications/list.html?state=populated` or `/applications/submit.html?state=error`.
