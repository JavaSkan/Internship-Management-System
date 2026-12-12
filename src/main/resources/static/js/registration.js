import { exampleData, feedback, fillForm } from "./page.js";
import { isPreview } from "./shell.js";

const registrationUrl = "/api/registration";
const form = document.getElementById("registration-form");
const { userType, organizationMode, organizationId, password } = form.elements;
const submit = form.querySelector("[type=submit]");
const studentFields = document.getElementById("student-fields");
const universityMode = document.getElementById("university-mode");
const organizationPicker = document.getElementById("organization-picker");
const organizationLabel = document.getElementById("organization-label");
const organizationStatus = document.getElementById("organization-status");
const organizationGuidance = document.getElementById("organization-guidance");
const retryOrganizations = document.getElementById("retry-organizations");
const errorList = document.getElementById("registration-errors");
const passwordError = document.getElementById("password-error");
const preview = await exampleData();
let organizationRequest;

function registrationMode() {
    switch (userType.value) {
        case "STUDENT":
        case "COMPANY_RECRUITER":
            return "EXISTING_ORGANIZATION";
        case "COMPANY_ADMIN":
            return "NEW_ORGANIZATION";
        case "UNIVERSITY_ADMIN":
            return organizationMode.value;
        default:
            return "";
    }
}

async function updateRoleFields(initialOrganization = "") {
    organizationRequest?.abort();
    const student = userType.value === "STUDENT";
    const universityAdmin = userType.value === "UNIVERSITY_ADMIN";
    const mode = registrationMode();
    studentFields.hidden = studentFields.disabled = !student;
    universityMode.hidden = organizationMode.disabled = !universityAdmin;
    organizationGuidance.hidden = mode !== "NEW_ORGANIZATION";
    organizationGuidance.textContent = "You can create your organization after verifying your email and signing in.";

    const existing = mode === "EXISTING_ORGANIZATION";
    organizationPicker.hidden = !existing;
    organizationId.disabled = true;
    organizationId.replaceChildren();
    retryOrganizations.hidden = true;
    organizationStatus.textContent = "";
    submit.disabled = !mode || existing;
    if (!existing) return;

    const company = userType.value === "COMPANY_RECRUITER";
    const directory = company ? "companies" : "universities";
    organizationLabel.textContent = company ? "Company" : "University";
    organizationStatus.textContent = "Loading organizations…";
    const request = new AbortController();
    organizationRequest = request;
    try {
        let options = preview[directory];
        if (!isPreview) {
            const response = await fetch(registrationUrl + "/" + directory, {
                headers: { Accept: "application/json" },
                signal: request.signal
            });
            if (!response.ok) throw new Error("Organization list unavailable");
            options = await response.json();
        }
        if (request.signal.aborted) return;
        const choices = options.map(({ id, name }) => new Option(name, String(id)));
        organizationId.replaceChildren(new Option("Choose " + (company ? "a company" : "a university"), ""), ...choices);
        organizationId.value = String(initialOrganization);
        organizationId.disabled = submit.disabled = choices.length === 0;
        organizationStatus.textContent = choices.length ? "" : "No " + directory + " are available for registration.";
        retryOrganizations.hidden = choices.length > 0;
    } catch {
        if (request.signal.aborted) return;
        organizationStatus.textContent = "The organization list could not be loaded.";
        retryOrganizations.hidden = false;
    }
}

function registrationData() {
    const fields = new FormData(form);
    const mode = registrationMode();
    return {
        userType: fields.get("userType"),
        firstName: fields.get("firstName").trim(),
        lastName: fields.get("lastName").trim(),
        email: fields.get("email").trim(),
        password: fields.get("password"),
        phoneNumber: fields.get("phoneNumber").trim() || null,
        studentNumber: fields.get("studentNumber")?.trim() ?? null,
        academicYear: fields.get("academicYear")?.trim() ?? null,
        specialization: fields.get("specialization")?.trim() ?? null,
        registrationContext: {
            mode,
            organizationId: mode === "EXISTING_ORGANIZATION" ? Number(fields.get("organizationId")) : null
        }
    };
}

function showResult(result) {
    if (result.status === "VALIDATION_ERROR") {
        feedback("Check your registration details.");
        const items = result.errors.map(message => {
            const item = document.createElement("li");
            item.textContent = message;
            return item;
        });
        errorList.replaceChildren(...items);
        errorList.hidden = items.length === 0;
        return;
    }
    const sent = result.status === "VERIFICATION_EMAIL_SENT";
    if (!sent && result.status !== "EMAIL_NOT_SENT") throw new Error("Unknown registration result");
    feedback("");
    const title = document.getElementById("result-title");
    title.textContent = sent ? "Check your inbox" : "Verification email could not be sent";
    document.getElementById("result-message").textContent = sent
        ? "Open the verification link within 24 hours to complete registration."
        : "Your registration is pending. Request a new verification link using the same email address.";
    document.getElementById("resend-link").hidden = sent;
    password.value = "";
    form.hidden = true;
    document.getElementById("registration-result").hidden = false;
    title.focus();
}

userType.addEventListener("change", () => {
    organizationMode.value = "";
    if (userType.value !== "STUDENT") {
        for (const field of studentFields.querySelectorAll("input")) field.value = "";
    }
    updateRoleFields();
});
organizationMode.addEventListener("change", () => updateRoleFields());
retryOrganizations.addEventListener("click", () => updateRoleFields());
password.addEventListener("input", () => {
    password.removeAttribute("aria-invalid");
    passwordError.textContent = "";
});

form.addEventListener("submit", async event => {
    event.preventDefault();
    if (submit.disabled) return;
    feedback("");
    errorList.hidden = true;
    if (!password.value.trim() || new TextEncoder().encode(password.value).length > 72) {
        passwordError.textContent = "Enter a password of at most 72 UTF-8 bytes.";
        password.setAttribute("aria-invalid", "true");
        password.focus();
        return;
    }
    const payload = registrationData();
    // Disable edits while this submission is in flight.
    const enabledControls = Array.from(form.elements).filter(control => !control.disabled);
    for (const control of enabledControls) control.disabled = true;
    feedback("Sending verification email…");
    try {
        if (isPreview) {
            if (preview.registrationResult) showResult(preview.registrationResult);
            else feedback("This mock preview is unavailable. Start the F1 preview to try registration.");
            return;
        }
        const response = await fetch(registrationUrl, {
            method: "POST",
            headers: { Accept: "application/json", "Content-Type": "application/json" },
            body: JSON.stringify(payload)
        });
        if (response.status === 404 || response.status === 405) {
            feedback("Registration is currently unavailable.");
            return;
        }
        const result = await response.json();
        if (!response.ok && !["VALIDATION_ERROR", "EMAIL_NOT_SENT"].includes(result.status)) {
            throw new Error("Registration failed");
        }
        showResult(result);
    } catch {
        feedback("We could not confirm your registration. Try again later.");
    } finally {
        for (const control of enabledControls) control.disabled = false;
    }
});

fillForm(preview.formValues);
await updateRoleFields(preview.formValues?.organizationId);
