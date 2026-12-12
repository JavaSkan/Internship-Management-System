import { requestJson } from "./api.js?v=access-1";
import { exampleData, feedback, fillForm } from "./page.js?v=preview-2";
import { isPreview } from "./shell.js?v=preview-2";

const form = document.getElementById("login-form");
const submit = form.querySelector('button[type="submit"]');

function destination({ accessLevel, userType }) {
    if (accessLevel === "ORGANIZATION_CREATION") return "/organizations/form.html";
    if (accessLevel === "ADMINISTRATION") return "/organizations/details.html";
    if (accessLevel === "FULL_ROLE_ACCESS" && userType === "COMPANY_RECRUITER") return "/applications/list.html";
    if (userType === "STUDENT") return "/offers/list.html";
    return "/accounts/profile.html";
}

form.addEventListener("submit", async event => {
    event.preventDefault();
    if (isPreview) {
        feedback("Mock preview. Open the sign-in page without a preview state to use your account.");
        return;
    }
    submit.disabled = true;
    feedback("Signing in…");
    try {
        await requestJson("/api/auth/csrf");
        await requestJson("/api/auth/login", { method: "POST", body: new URLSearchParams(new FormData(form)) },
            { signIn: "Invalid email or password, or your email still needs verification." });
        const session = await requestJson("/api/auth/me");
        location.assign(destination(session));
    } catch (error) {
        feedback(error.message);
        submit.disabled = false;
    } finally {
        form.elements.password.value = "";
    }
});

if (isPreview) {
    const data = await exampleData();
    fillForm(data.formValues);
} else if (new URLSearchParams(location.search).has("passwordChanged")) {
    feedback("Password updated. Sign in with your new password.");
}
submit.disabled = false;
