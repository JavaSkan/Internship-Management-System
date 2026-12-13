import { requestJson } from "./api.js?v=prototype-1";
import { feedback } from "./page.js?v=prototype-1";

const form = document.getElementById("login-form");
const submit = form.querySelector('button[type="submit"]');
const query = new URLSearchParams(location.search);

function destination(account) {
    const next = query.get("next");
    const workspacePage = /^\/(accounts\/(dashboard|profile)|(?:applications|companies|documents|internships|notifications|offers|organizations)\/[a-z-]+)\.html(?:[?#]|$)/;
    if (workspacePage.test(next ?? "")) return next;
    return account.accessLevel === "ORGANIZATION_CREATION"
        ? "/organizations/form.html" : "/accounts/dashboard.html";
}

form.addEventListener("submit", async event => {
    event.preventDefault();
    submit.disabled = true;
    feedback("Signing in…");
    try {
        await requestJson("/api/auth/csrf");
        await requestJson("/api/auth/login", { method: "POST", body: new URLSearchParams(new FormData(form)) },
            { signIn: "Invalid email or password, or your email still needs verification." });
        const account = await requestJson("/api/auth/me");
        location.replace(destination(account));
    } catch (error) {
        feedback(error.message);
        submit.disabled = false;
    } finally {
        form.elements.password.value = "";
    }
});

if (query.has("passwordChanged")) feedback("Password updated. Sign in with your new password.");
if (query.get("accountDeletion") === "DELETED") feedback("Your account has been deleted.");
if (query.get("accountDeletion") === "PENDING") feedback("Your account is disabled while we finish deleting your files.");
if (query.has("organizationClosed")) feedback("Your organization has been closed.");
if (query.has("administrationTransferred")) feedback("Administration has been transferred.");

try {
    const account = await requestJson("/api/auth/me");
    location.replace(destination(account));
} catch (error) {
    if (error.status !== 401) feedback(error.message);
    submit.disabled = false;
}
