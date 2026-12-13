import { requestJson } from "./api.js?v=prototype-1";
import { feedback, fillForm, livePageData } from "./page.js?v=prototype-1";
import { confirmAccountDeletion } from "./account-deletion.js?v=sd20-1";

const profileForm = document.getElementById("profile-form");
const passwordForm = document.getElementById("password-form");
const signOut = document.getElementById("sign-out");
const deleteAccount = document.getElementById("delete-account");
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

deleteAccount.addEventListener("click", async () => {
    deleteAccount.disabled = true;
    feedback("");
    try {
        const status = await confirmAccountDeletion("me", "Permanently delete your IMS account? This cannot be undone.");
        if (!status) return;

        profileForm.reset();
        passwordForm.reset();
        document.getElementById("main-content").dataset.hasRecord = "false";
        document.getElementById("workspace-navigation")?.remove();
        location.replace("/accounts/login.html?" + new URLSearchParams({ accountDeletion: status }));
    } catch (error) {
        feedback(error.message);
    } finally {
        deleteAccount.disabled = false;
    }
});

const data = await livePageData(async () => ({ profile: await requestJson("/api/profile") }));
if (data.profile) {
    fillForm(data.profile);
    passwordForm.hidden = false;
    signOut.hidden = false;
    deleteAccount.hidden = false;
}
