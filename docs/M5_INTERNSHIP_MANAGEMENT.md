# Internship Management integration

The implementation follows SD17, SD18, SD20 and SD21, the class diagram's Internship entity, and pages 7–9 of the implementation repartition.

## Approval and overlap

`InternshipControl` implements the `ApplicationPorts.Internships` contract used by M2. The SD17 call joins the application approval transaction, verifies the approved application identity and stores the supplied reserved dates. A unique application foreign key enforces one internship per application. An exact repeat leaves the existing internship intact. A mismatched request fails.

The internship retains the application reference and its date snapshot. The student and university come from the application and the company comes from the offer. The overlap query includes the first and last day and excludes cancelled internships.

## Live endpoints

| Endpoint | Behavior |
| --- | --- |
| `GET /api/internships` | Lists the student's own internships, the current recruiter's assigned internships or the current university administrator's internships. The recruiter can add `eligibleOnly=true` to show internships they can cancel. |
| `GET /api/internships/{id}` | Returns internship details after checking ownership or current assignment. |
| `POST /api/internships/{id}/cancel` | Accepts JSON with a nonblank `reason`. The active assigned recruiter can cancel through the end date inclusive. Returns `204` on success. The status becomes `CANCELLED` and the application remains `APPROVED`. |

Account and offer lookups use the existing application ports. SD18 uses `Notifications.notifyUser` with `INTERNSHIP_CANCELLED`, the application ID and the reason. The adapter must persist or enqueue the notification in the cancellation transaction. The recipients are the surviving student and current university administrator. The live workflow needs those owner adapters and the application's PostgreSQL schema.

## Account and organization cleanup

`IInternshipManagement` provides ongoing-internship checks and transactional cancellation hooks. M1 or M3 authorizes cleanup first, then calls the relevant hook before erasing application identities or detaching university and offer links. M3 supplies the closing company's offer IDs with the offer locks held, or calls the university hook with the university closure lock held.

Each hook locks and checks all affected internships before changing any of them. An ongoing internship blocks the operation. Future confirmed internships become cancelled, identifying free text is cleared, and the hook returns internal IDs for the initiating owner to coordinate notifications. Completed internships and approved application statuses are retained. Repeating cleanup produces no duplicate cancellation results.

Verify in the isolated development database that a saved approval has exactly one internship, an internship save failure rolls back approval, a repeated cancellation is refused, and a cleanup request with any ongoing internship leaves all affected records intact.
