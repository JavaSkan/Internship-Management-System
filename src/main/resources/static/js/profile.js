import { requestJson } from "./api.js?v=access-1";
import { exampleData, feedback, fillForm, livePageData } from "./page.js?v=preview-2";
import { isPreview } from "./shell.js?v=preview-2";

const profileForm = document.getElementById("profile-form");
const passwordForm = document.getElementById("password-form");
const signOut = document.getElementById("sign-out");

async function submit(control, message, action) {
    control.disabled = true;
    feedback(message);
    try {
        await requestJson("/api/auth/csrf");
        await action();
    } catch (error) {
        feedback(error.message);
    } finally {
        control.disabled = false;
    }
}

profileForm.addEventListener("submit", event => {
    event.preventDefault();
    if (isPreview) {
        feedback("Mock preview. Profile changes are available on the live page.");
        return;
    }
    const { firstName, lastName, phoneNumber } = Object.fromEntries(new FormData(profileForm));
    submit(profileForm.querySelector('button[type="submit"]'), "Saving profile…", async () => {
        const profile = await requestJson("/api/profile", { method: "POST", body: { firstName, lastName, phoneNumber } });
        fillForm(profile);
        feedback("Profile saved.");
    });
});

passwordForm.addEventListener("submit", event => {
    event.preventDefault();
    const body = Object.fromEntries(new FormData(passwordForm));
    submit(passwordForm.querySelector('button[type="submit"]'), "Changing password…", async () => {
        await requestJson("/api/profile/password", { method: "POST", body });
        passwordForm.reset();
        location.assign("/accounts/login.html?passwordChanged=true");
    });
});

signOut.addEventListener("click", () => submit(signOut, "Signing out…", async () => {
    await requestJson("/api/auth/logout", { method: "POST" });
    location.assign("/accounts/login.html");
}));

const data = isPreview ? await exampleData() : await livePageData(async () => ({ profile: await requestJson("/api/profile") }));
if (data.profile) {
    fillForm(data.profile);
    passwordForm.hidden = isPreview;
    signOut.hidden = isPreview;
}
