# SD20 account deletion REST API

Account deletion requires an authenticated IMS session and an [erasure-enabled deployment](../README.md#enable-account-erasure). Use same-origin requests so the browser sends the session cookie. For each deletion POST, use the current `XSRF-TOKEN` cookie value as the `X-XSRF-TOKEN` header. `GET /api/auth/csrf` returns `204 No Content` and makes the cookie available when needed. Request JSON responses with `Accept: application/json`.

## Endpoints

| Method and path | Purpose | Success |
| --- | --- | --- |
| `GET /api/accounts/me/deletion-eligibility` | Check the signed-in account. | `204 No Content` with an empty body |
| `GET /api/accounts/{accountId}/deletion-eligibility` | Check the account identified by a UUID. | `204 No Content` with an empty body |
| `POST /api/accounts/me/delete` | Delete the signed-in account. | `200 OK` or `202 Accepted` with JSON |
| `POST /api/accounts/{accountId}/delete` | Delete the account identified by a UUID. | `200 OK` or `202 Accepted` with JSON |

Send the following body with `Content-Type: application/json` after the user confirms deletion. The POST checks eligibility again, so the frontend must handle a refusal even after a successful GET.

```json
{"confirmed":true}
```

Users can delete their own account. A current active company administrator can delete a recruiter in their company. A current active university administrator can delete a student in their university. An ongoing internship blocks student deletion. An incumbent administrator must transfer administration, and an administrator with outstanding institutional reviews must transfer those reviews before deletion.

## Deletion responses

| HTTP status | JSON body | Frontend behavior |
| --- | --- | --- |
| `200 OK` | `{"status":"DELETED"}` | Show that account deletion completed. |
| `202 Accepted` | `{"status":"PENDING"}` | Show that the account is disabled while file erasure completes. The worker handles retries. |

Both responses use `application/json`. For self-deletion, the server signs the caller out for either response. Redirect to sign-in and show the message for the returned status. When an administrator deletes a member, the administrator keeps their session and the member loses access for either response.

`202` carries only the `status` field. SD20 exposes no job URL or polling endpoint. Eligibility checks report whether deletion is allowed. While erasure is queued, a repeated POST from an authorized administrator returns `202`. Once the target account is gone, the same POST returns `404`.

## Error responses

| HTTP status | When it occurs |
| --- | --- |
| `400 Bad Request` | The confirmation is false or missing, the request body is missing or malformed, or the path parameter is an invalid UUID. |
| `401 Unauthorized` | The session is missing, expired, or revoked. A POST must first pass the CSRF check. |
| `403 Forbidden` | The caller cannot delete the target account, or the POST fails CSRF validation. |
| `404 Not Found` | The target UUID does not identify an existing account. |
| `409 Conflict` | An eligibility rule blocks deletion, or a document selected for erasure is still attached to another account's application. |
| `415 Unsupported Media Type` | The confirmation is sent with an unsupported body format. |
| `503 Service Unavailable` | Account erasure is disabled for the deployment. |

Deletion-specific errors use `application/problem+json`. Use `detail` for the displayed error message when present.

```json
{
  "detail": "Transfer administration to a successor before deleting this account.",
  "status": 409,
  "title": "Conflict"
}
```

Security and request-parsing errors can use the application's default `application/json` error body. Use the HTTP status for handling and `error` as a fallback message.

```json
{
  "timestamp": "2026-12-13T15:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "path": "/api/accounts/me/delete"
}
```
