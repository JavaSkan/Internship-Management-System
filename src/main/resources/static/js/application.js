import { addOption, detailsLink, exampleData, feedback, fillForm, livePageData, pendingAction, recordItem,
    setText, statusLabel } from "./page.js?v=preview-2";
import { isPreview, previewPath, previewRole } from "./shell.js?v=preview-2";

const base = "/api/applications";
const params = new URLSearchParams(location.search);
const id = params.get("id");
const offerId = params.get("offerId");
const list = document.getElementById("applications");
const form = document.getElementById("application-form");
const decisionForm = document.getElementById("decision-form");
const detailUrl = id ? base + "/" + encodeURIComponent(id) : null;

async function request(url, { method = "GET", body } = {}) {
    const headers = { Accept: "application/json" };
    if (body && !(body instanceof FormData)) {
        headers["Content-Type"] = "application/json";
        body = JSON.stringify(body);
    }
    if (method === "POST") {
        const csrf = document.cookie.split("; ").find(cookie => cookie.startsWith("XSRF-TOKEN="));
        if (csrf) headers["X-XSRF-TOKEN"] = decodeURIComponent(csrf.slice("XSRF-TOKEN=".length));
    }
    const response = await fetch(url, { method, body, headers });
    if (response.status === 204) return null;
    const payload = await response.json().catch(() => null);
    if (!response.ok || !payload) {
        const fallback = response.status === 401 ? "Sign in to access applications."
            : response.status === 413 ? "The upload exceeds the server size limit."
            : "The application request could not be completed.";
        throw new Error(payload?.detail || fallback);
    }
    return payload;
}

const data = isPreview ? await exampleData() : await livePageData(() => {
    if (list) return request(base + (params.get("acceptedOnly") === "true" ? "?acceptedOnly=true" : ""));
    if (form) return offerId ? request(base + "/form?offerId=" + encodeURIComponent(offerId)) : {};
    return detailUrl ? request(detailUrl) : {};
});

if (list) {
    const role = data.userType || previewRole;
    const university = role === "UNIVERSITY_ADMIN" || (isPreview && params.get("stage") === "university");
    const recruiter = role === "COMPANY_RECRUITER";
    const empty = document.getElementById("empty");
    const acceptedOnly = params.get("acceptedOnly") === "true";
    const applications = (data.applications || []).filter(application =>
        !isPreview || !acceptedOnly || university || recruiter || application.status === "ACCEPTED");
    if (university) {
        setText("applications-heading", "University approvals");
        empty.textContent = "No applications are awaiting university approval.";
    } else if (recruiter) {
        empty.textContent = "No applications for your assigned offers.";
    } else if (acceptedOnly) {
        setText("applications-heading", "Accepted applications");
        empty.textContent = "No accepted applications are waiting for your confirmation.";
    }
    document.getElementById("browse-offers").hidden = university || recruiter;
    const filter = document.getElementById("application-filter");
    filter.hidden = isPreview || data.userType !== "STUDENT";
    if (acceptedOnly) {
        filter.href = "/applications/list.html";
        filter.textContent = "View all applications";
    }
    const party = university || recruiter ? "Student" : "Company";
    setText("application-party", party);
    empty.hidden = applications.length > 0;
    list.closest("table").hidden = applications.length === 0;
    for (const application of applications) {
        const path = university ? "/applications/review.html?stage=university" : "/applications/details.html";
        const title = detailsLink(path, application.id, application.offerTitle || "Application " + application.id);
        const row = list.insertRow();
        row.setAttribute("role", "row");
        for (const [label, value] of [
            ["Internship", title],
            [party, (university || recruiter ? application.studentName : application.companyName) || "—"],
            ["Status", statusLabel(application.status)]
        ]) {
            const heading = document.createElement("span");
            heading.className = "cell-label";
            heading.setAttribute("aria-hidden", "true");
            heading.textContent = label;
            const content = document.createElement("span");
            if (label === "Status") content.className = "status-chip";
            content.append(value);
            const cell = row.insertCell();
            cell.setAttribute("role", "cell");
            cell.append(heading, content);
        }
    }
}

if (form && data.offer) {
    const fields = form.elements;
    setText("offer-description", [data.offer.title, data.offer.companyName].filter(Boolean).join(" · "));
    for (const file of data.cvs || []) addOption(fields.cvId, file.id, file.fileName);
    for (const file of data.coverLetters || []) addOption(fields.coverLetterId, file.id, file.fileName);
    fillForm({ cvId: data.currentCvId, ...data.formValues });
    for (const file of data.documents || []) {
        const label = document.createElement("label");
        const checkbox = document.createElement("input");
        checkbox.type = "checkbox";
        checkbox.name = "documentIds";
        checkbox.value = file.id;
        checkbox.checked = (data.formValues?.documentIds || []).map(String).includes(String(file.id));
        label.append(checkbox, " " + file.fileName);
        document.getElementById("documents").append(label);
    }
    for (const [saved, upload] of [[fields.cvId, fields.cvFile], [fields.coverLetterId, fields.coverLetterFile]]) {
        saved.addEventListener("change", () => { if (saved.value) upload.value = ""; });
        upload.addEventListener("change", () => { if (upload.files.length) saved.value = ""; });
    }
    form.addEventListener("submit", event => {
        event.preventDefault();
        if ((!fields.cvId.value && !fields.cvFile.files.length) || (!fields.coverLetterId.value && !fields.coverLetterFile.files.length)) {
            feedback("Select or upload one CV and one cover letter.");
            return;
        }
        const uploads = [...fields.cvFile.files, ...fields.coverLetterFile.files, ...fields.supportingFiles.files];
        if (uploads.some(file => file.size > 5 * 1024 * 1024)) {
            feedback("Each PDF must be at most 5 MB.");
            return;
        }
        const payload = new FormData(form);
        for (const name of ["cvId", "coverLetterId", "cvFile", "coverLetterFile", "supportingFiles"]) {
            if (!fields[name].value) payload.delete(name);
        }
        payload.set("offerId", data.offer.id);
        perform(form.querySelector("button"), async () => {
            const result = await request(base, { method: "POST", body: payload });
            location.assign("/applications/details.html?id=" + result.id);
        }, "Submission validated in the mock preview.");
    });
}

if (decisionForm && data.application) {
    const stage = data.reviewStage || params.get("stage");
    const university = stage === "university";
    const decision = decisionForm.elements.decision;
    const reason = decisionForm.elements.reason;
    if (university) {
        const back = document.querySelector('a[href^="/applications/list.html"]');
        back.href = previewPath("/applications/list.html?stage=university");
        back.textContent = "Back to approvals";
        decision.options[1].value = "APPROVE";
        decision.options[1].textContent = "Approve application";
    }
    setText("review-summary", [data.application.offerTitle, data.application.studentName,
        data.application.companyName, statusLabel(data.application.status)].filter(Boolean).join(" · "));
    document.getElementById("review-details").href = detailsLink("/applications/details.html", data.application.id, "").href;
    fillForm(data.formValues);
    const reasonRequired = () => { reason.required = university && decision.value === "REJECT"; };
    decision.addEventListener("change", reasonRequired);
    reasonRequired();
    decisionForm.hidden = !isPreview && !data.canReview;
    decisionForm.addEventListener("submit", event => {
        event.preventDefault();
        perform(decisionForm.querySelector("button"), async () => {
            await request(detailUrl + "/decision", { method: "POST", body: { decision: decision.value, reason: reason.value } });
            location.assign("/applications/details.html?id=" + encodeURIComponent(id));
        }, "Decision validated in the mock preview.");
    });
}

const actions = document.getElementById("application-actions");
if (actions && data.application) {
    for (const name of ["offerTitle", "companyName", "studentName"]) setText(name, data.application[name]);
    setText("status", statusLabel(data.application.status));
    setText("motivation", data.motivation);
    setText("decisionReason", data.decisionReason);
    setText("reserved-dates", data.reservedStartDate ? data.reservedStartDate + " – " + data.reservedEndDate : null);
    if (data.studentProfile) {
        setText("academic-year", data.studentProfile.academicYear);
        setText("specialization", data.studentProfile.specialization);
        document.getElementById("student-profile").hidden = false;
    }
    for (const file of data.submittedDocuments || []) {
        let title = file.fileName;
        if (!isPreview) {
            title = document.createElement("a");
            title.href = detailUrl + "/documents/" + encodeURIComponent(file.id);
            title.textContent = file.fileName;
        }
        document.getElementById("documents").append(recordItem(title, [statusLabel(file.type)]));
    }
    if (data.canReview) {
        const path = data.reviewStage === "university" ? "/applications/review.html?stage=university" : "/applications/review.html";
        actions.append(detailsLink(path, data.application.id, "Review application"));
    }
    if (data.canConfirm) actions.append(applicationAction("Confirm acceptance", "confirm"));
    if (data.canWithdraw) actions.append(applicationAction("Withdraw application", "withdraw"));
}

function applicationAction(label, path) {
    if (isPreview) return pendingAction(label);
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = label;
    button.addEventListener("click", () => {
        if (path === "withdraw" && !window.confirm("Withdraw this application?")) return;
        perform(button, async () => {
            await request(detailUrl + "/" + path, { method: "POST" });
            location.reload();
        });
    });
    return button;
}

async function perform(button, action, mockMessage) {
    if (isPreview) {
        feedback(mockMessage);
        return;
    }
    button.disabled = true;
    feedback("");
    try {
        await action();
    } catch (error) {
        feedback(error.message);
    } finally {
        button.disabled = false;
    }
}
