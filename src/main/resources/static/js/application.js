import { addOption, detailsLink, feedback, fillForm, livePageData,
    setText, showPageVariant, statusLabel } from "./page.js?v=prototype-1";
import { requestJson } from "./api.js?v=prototype-1";
import { applicationDetailsPath, applicationsUrl as base, getApplication,
    renderApplication, requestApplication as request } from "./application-details.js";

const params = new URLSearchParams(location.search);
const id = params.get("id");
const offerId = params.get("offerId");
const list = document.getElementById("applications");
const form = document.getElementById("application-form");
const decisionForm = document.getElementById("decision-form");
const detailUrl = id ? base + "/" + encodeURIComponent(id) : null;

const data = await livePageData(() => {
    if (list) return request(base + (params.get("acceptedOnly") === "true" ? "?acceptedOnly=true" : ""));
    if (form) return offerId ? request(base + "/form?offerId=" + encodeURIComponent(offerId)) : {};
    return detailUrl ? getApplication(id) : {};
});

if (list) {
    const role = data.userType;
    const university = role === "UNIVERSITY_ADMIN";
    const recruiter = role === "COMPANY_RECRUITER";
    const empty = document.getElementById("empty");
    const acceptedOnly = params.get("acceptedOnly") === "true";
    const applications = data.applications || [];
    let heading;
    if (university) {
        heading = "University approvals";
        empty.textContent = "No applications are awaiting university approval.";
    } else if (recruiter) {
        empty.textContent = "No applications for your assigned offers.";
    } else if (role === "STUDENT") {
        heading = acceptedOnly ? "Accepted applications" : "My applications";
        if (acceptedOnly) empty.textContent = "No accepted applications are waiting for your confirmation.";
    }
    showPageVariant("applications-heading", heading);
    document.getElementById("browse-offers").hidden = role !== "STUDENT";
    const filter = document.getElementById("application-filter");
    filter.hidden = data.userType !== "STUDENT";
    if (acceptedOnly) {
        filter.href = "/applications/list.html";
        filter.textContent = "View all applications";
    }
    const party = university || recruiter ? "Student" : "Company";
    setText("application-party", party);
    empty.hidden = !data.applications || applications.length > 0;
    list.closest("table").hidden = applications.length === 0;
    for (const application of applications) {
        const title = detailsLink(applicationDetailsPath, application.id, application.offerTitle || "Application " + application.id);
        const row = list.insertRow();
        row.setAttribute("role", "row");
        row.dataset.applicationId = application.id;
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
            if (label === "Status") {
                content.className = "status-chip";
                content.dataset.status = application.status;
            }
            content.append(value);
            const cell = row.insertCell();
            cell.setAttribute("role", "cell");
            cell.append(heading, content);
        }
    }
    document.addEventListener("applicationstatuschange", ({ detail }) => {
        const row = list.querySelector(`[data-application-id="${CSS.escape(String(detail.id))}"]`);
        if (!row) return;
        if ((acceptedOnly && detail.status !== "ACCEPTED") || (university && detail.status !== "STUDENT_CONFIRMED")) {
            row.remove();
            empty.hidden = list.rows.length > 0;
            list.closest("table").hidden = list.rows.length === 0;
            return;
        }
        const status = row.querySelector(".status-chip");
        status.textContent = statusLabel(detail.status);
        status.dataset.status = detail.status;
    });
}

if (form && data.offer) {
    const fields = form.elements;
    setText("offer-description", [data.offer.title, data.offer.companyName].filter(Boolean).join(" · "));
    for (const file of data.cvs || []) addOption(fields.cvId, file.id, file.fileName);
    for (const file of data.coverLetters || []) addOption(fields.coverLetterId, file.id, file.fileName);
    fillForm({ cvId: data.currentCvId ?? "" });
    for (const file of data.documents || []) {
        const label = document.createElement("label");
        const checkbox = document.createElement("input");
        checkbox.type = "checkbox";
        checkbox.name = "documentIds";
        checkbox.value = file.id;
        label.append(checkbox, " " + file.fileName);
        document.getElementById("documents").append(label);
    }
    for (const [saved, upload] of [[fields.cvId, fields.cvFile], [fields.coverLetterId, fields.coverLetterFile]]) {
        saved.addEventListener("change", () => { if (saved.value) upload.value = ""; });
        upload.addEventListener("change", () => { if (upload.files.length) saved.value = ""; });
    }
    form.addEventListener("submit", event => {
        event.preventDefault();
        const button = form.querySelector('button[type="submit"]');
        if (button.disabled) return;
        if ((!fields.cvId.value && !fields.cvFile.files.length) || (!fields.coverLetterId.value && !fields.coverLetterFile.files.length)) {
            submissionError("Select or upload one CV and one cover letter.");
            return;
        }
        const uploads = [...fields.cvFile.files, ...fields.coverLetterFile.files, ...fields.supportingFiles.files];
        if (uploads.some(file => file.size > 5 * 1024 * 1024)) {
            submissionError("Each PDF must be at most 5 MB.");
            return;
        }
        const payload = new FormData(form);
        for (const name of ["cvId", "coverLetterId", "cvFile", "coverLetterFile", "supportingFiles"]) {
            if (!fields[name].value) payload.delete(name);
        }
        payload.set("offerId", data.offer.id);
        perform(button, async () => {
            const result = await request(base, { method: "POST", body: payload });
            form.hidden = true;
            document.getElementById("view-submission").href = detailsLink(applicationDetailsPath, result.id, "").href;
            document.getElementById("submission-confirmation").hidden = false;
            const title = document.getElementById("submission-heading");
            title.textContent = "Application submitted";
            title.focus();
        }, submissionError, "Sending application…");
    });
}

function submissionError(message) {
    feedback(message);
    const output = document.getElementById("feedback");
    output.classList.add("notice-error");
    output.focus();
}

if (decisionForm && data.application) {
    const stage = data.reviewStage || params.get("stage");
    const university = stage === "university";
    const decision = decisionForm.elements.decision;
    const reason = decisionForm.elements.reason;
    const button = decisionForm.querySelector('button[type="submit"]');
    if (university) {
        const back = document.querySelector('a[href^="/applications/list.html"]');
        back.href = "/applications/list.html?stage=university";
        back.textContent = "Back to approvals";
        decision.options[1].value = "APPROVE";
        decision.options[1].textContent = "Approve application";
    }
    setText("review-summary", [data.application.offerTitle, data.application.studentName,
        data.application.companyName, statusLabel(data.application.status)].filter(Boolean).join(" · "));
    document.getElementById("review-details").href = detailsLink("/applications/details.html", data.application.id, "").href;
    function updateDecision() {
        reason.required = university && decision.value === "REJECT";
        button.disabled = !decision.value;
        button.textContent = decision.value ? decision.selectedOptions[0].textContent : "Record decision";
    }
    decision.addEventListener("change", updateDecision);
    updateDecision();
    decisionForm.hidden = !data.canReview;
    decisionForm.addEventListener("submit", async event => {
        event.preventDefault();
        if (button.disabled) return;
        const body = { decision: decision.value, reason: reason.value };
        decision.disabled = reason.disabled = true;
        try {
            await perform(button, async () => {
                await request(detailUrl + "/decision", { method: "POST", body });
                location.assign("/applications/details.html?id=" + encodeURIComponent(id));
            });
        } finally {
            decision.disabled = reason.disabled = false;
        }
    });
}

const details = document.getElementById("application-details");
if (details && data.application) renderApplication(details, data);

async function perform(button, action, showError = feedback, waiting = "Saving decision…") {
    button.disabled = true;
    feedback(waiting);
    try {
        await requestJson("/api/auth/csrf");
        await action();
    } catch (error) {
        showError(error.message);
    } finally {
        button.disabled = false;
    }
}
