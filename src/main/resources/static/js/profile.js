import { requestJson } from "./api.js?v=prototype-1";
import { feedback, fillForm, livePageData } from "./page.js?v=prototype-1";
import { confirmAccountDeletion } from "./account-deletion.js?v=sd20-1";
import { showAvatar } from "./avatar.js";
import { pulseSuccess } from "./motion.js";

const profileForm = document.getElementById("profile-form");
const passwordForm = document.getElementById("password-form");
const signOut = document.getElementById("sign-out");
const pictureForm = document.getElementById("picture-form");
const savePicture = document.getElementById("save-picture");
const removePicture = document.getElementById("remove-picture");
const avatar = document.getElementById("profile-avatar");
const deletion = document.getElementById("delete-account");
let name = "";

async function submit(control, message, action, announce = feedback) {
    control.disabled = true;
    announce(message);
    try {
        await requestJson("/api/auth/csrf");
        await action();
    } catch (error) {
        announce(error.message);
    } finally {
        control.disabled = false;
    }
}

function pictureFeedback(message, success = false) {
    const output = document.getElementById("picture-feedback");
    output.textContent = message;
    output.classList.toggle("feedback-success", success);
    output.hidden = !message;
}

function refreshPicture() {
    removePicture.hidden = true;
    savePicture.textContent = "Upload picture";
    showAvatar(avatar, name, () => {
        removePicture.hidden = false;
        savePicture.textContent = "Change picture";
    });
}

async function updatePicture(control, suffix, body, success) {
    if (savePicture.disabled || removePicture.disabled) return;
    savePicture.disabled = removePicture.disabled = true;
    await submit(control, suffix ? "Removing picture…" : "Uploading picture…", async () => {
        await requestJson("/api/profile/picture" + suffix, { method: "POST", body });
        pictureForm.reset();
        refreshPicture();
        document.dispatchEvent(new CustomEvent("profilepicturechange"));
        pictureFeedback(success, true);
        pulseSuccess(avatar);
    }, pictureFeedback);
    savePicture.disabled = removePicture.disabled = false;
}

pictureForm.addEventListener("submit", event => {
    event.preventDefault();
    const file = pictureForm.elements.file.files[0];
    if (!file || file.size > 2 * 1024 * 1024) {
        pictureFeedback("Choose a JPG or PNG image up to 2 MB.");
        return;
    }
    updatePicture(savePicture, "", new FormData(pictureForm), "Profile picture saved.");
});
removePicture.addEventListener("click", () => updatePicture(removePicture, "/remove", null, "Profile picture removed."));

profileForm.addEventListener("submit", event => {
    event.preventDefault();
    const { firstName, lastName, phoneNumber } = Object.fromEntries(new FormData(profileForm));
    const button = profileForm.querySelector('button[type="submit"]');
    submit(button, "Saving profile…", async () => {
        const profile = await requestJson("/api/profile", { method: "POST", body: { firstName, lastName, phoneNumber } });
        fillForm(profile);
        name = `${profile.firstName} ${profile.lastName}`;
        refreshPicture();
        feedback("Profile saved.");
        document.getElementById("feedback").classList.add("feedback-success");
        pulseSuccess(button);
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

deletion.addEventListener("click", async () => {
    const status = document.getElementById("deletion-feedback");
    status.hidden = false;
    status.textContent = "Checking whether your account can be deleted…";
    deletion.disabled = true;
    try {
        const deletionStatus = await confirmAccountDeletion("me",
            "Permanently delete your IMS account and personal data? This cannot be undone.",
            () => { status.textContent = "Deleting your account…"; });
        if (!deletionStatus) {
            status.hidden = true;
            return;
        }

        pictureForm.reset();
        profileForm.reset();
        passwordForm.reset();
        document.getElementById("main-content").dataset.hasRecord = "false";
        document.getElementById("workspace-navigation")?.remove();
        location.replace("/accounts/login.html?" + new URLSearchParams({ accountDeletion: deletionStatus }));
    } catch (error) {
        status.textContent = error.message;
    } finally {
        deletion.disabled = false;
    }
});

const data = await livePageData(async () => ({ profile: await requestJson("/api/profile") }));
if (data.profile) {
    fillForm(data.profile);
    name = `${data.profile.firstName} ${data.profile.lastName}`;
    refreshPicture();
    passwordForm.hidden = false;
    signOut.hidden = false;
    deletion.hidden = false;
}
