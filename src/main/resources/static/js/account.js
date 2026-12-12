import { feedback, setText } from "./page.js?v=prototype-1";
import { requestJson } from "./api.js?v=prototype-1";

const form = document.getElementById("verification-resend");
const params = new URLSearchParams(location.hash ? location.hash.slice(1) : location.search);
const token = params.get("token");
const verify = document.getElementById("verify-email");
if (token || location.hash) history.replaceState(null, "", location.pathname);
const messages = {
    INVALID_LINK: "This verification link is invalid. Request a new link below.",
    EXPIRED_LINK: "This verification link has expired. Request a new link below.",
    ALREADY_REGISTERED: "This link has already been used. You can continue to sign in.",
    VERIFICATION_SUCCESSFUL: "Your email address is verified. You can continue to sign in.",
    DEPENDENCY_UNAVAILABLE: "Verification is temporarily unavailable. Try the link again later.",
    RETRY_REQUIRED: "Verification could not be completed. Try the link again."
};
function showStatus(status) {
    if (!Object.hasOwn(messages, status)) return;
    setText("verification-message", messages[status]);
    if (status === "VERIFICATION_SUCCESSFUL" || status === "ALREADY_REGISTERED") {
        setText("verification-title", "Email verified");
        form.hidden = true;
    }
}

showStatus(params.get("status"));
if (token) {
    setText("verification-message", "Confirm that you want to verify your email address.");
    verify.hidden = false;
    verify.addEventListener("click", async () => {
        verify.disabled = true;
        try {
            await requestJson("/api/auth/csrf");
            const result = await requestJson("/api/registration/verify", { method: "POST", body: { token } });
            showStatus(result.status);
            verify.hidden = result.status !== "RETRY_REQUIRED" && result.status !== "DEPENDENCY_UNAVAILABLE";
        } catch (error) {
            feedback(error.message);
        } finally {
            verify.disabled = false;
        }
    });
}

form.addEventListener("submit", async event => {
    event.preventDefault();
    const button = form.querySelector('button[type="submit"]');
    button.disabled = true;
    try {
        await requestJson("/api/auth/csrf");
        const result = await requestJson("/api/registration/resend", { method: "POST", body: { email: form.elements.email.value } });
        feedback(result === "NOT_SENT" ? "The verification email could not be sent. Try again later."
            : "If there is a pending registration for this address, check your inbox for a new link.");
    } catch (error) {
        feedback(error.message);
    } finally {
        button.disabled = false;
    }
});
