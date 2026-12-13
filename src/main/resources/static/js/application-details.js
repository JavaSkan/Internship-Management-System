import { detailsLink, recordItem, statusLabel } from "./page.js?v=prototype-1";
import { requestJson } from "./api.js?v=prototype-1";

export const applicationsUrl = "/api/applications";
export const applicationDetailsPath = "/applications/details.html";

export function requestApplication(url, options) {
    return requestJson(url, options, {
        signIn: "Sign in to access applications.",
        failure: "The application request could not be completed."
    });
}

export function getApplication(id) {
    return requestApplication(`${applicationsUrl}/${encodeURIComponent(id)}`);
}

export const applicationDetailsView = {
    title: "Application details",
    async render(container, id) {
        renderApplication(container, await getApplication(id));
    }
};

export function renderApplication(container, data, message = "") {
    const application = data.application;
    container.innerHTML = `
        <header class="record-heading"><h2></h2><p class="supporting-text"></p><span class="status-chip"></span></header>
        <p class="notice" role="status" hidden></p>
        <dl class="record-details" hidden></dl>
        <section class="details-panel-body" hidden><h3>Submitted documents</h3><ul class="record-list"></ul></section>
        <div class="actions"></div>`;
    container.querySelector("h2").textContent = application.offerTitle ?? "Internship application";
    const subtitle = container.querySelector(".supporting-text");
    subtitle.textContent = [application.companyName, application.studentName].filter(Boolean).join(" · ");
    subtitle.hidden = !subtitle.textContent;
    const status = container.querySelector(".status-chip");
    status.textContent = statusLabel(application.status);
    status.dataset.status = application.status;
    const notice = container.querySelector("[role=status]");
    notice.textContent = message;
    notice.hidden = !message;

    const fields = container.querySelector("dl");
    for (const [label, value] of [
        ["Decision reason", data.decisionReason],
        ["Motivation", data.motivation],
        ["Reserved dates", data.reservedStartDate && `${data.reservedStartDate} – ${data.reservedEndDate}`],
        ["Academic year", data.studentProfile?.academicYear],
        ["Specialization", data.studentProfile?.specialization]
    ]) {
        if (!value) continue;
        const term = document.createElement("dt");
        const description = document.createElement("dd");
        term.textContent = label;
        description.textContent = value;
        fields.append(term, description);
    }
    fields.hidden = !fields.childElementCount;

    const detailUrl = `${applicationsUrl}/${encodeURIComponent(application.id)}`;
    const documents = container.querySelector("ul");
    for (const file of data.submittedDocuments ?? []) {
        const link = document.createElement("a");
        link.href = `${detailUrl}/documents/${encodeURIComponent(file.id)}`;
        link.textContent = file.fileName;
        documents.append(recordItem(link, [statusLabel(file.type)]));
    }
    documents.closest("section").hidden = !documents.childElementCount;

    const actions = container.querySelector(".actions");
    if (data.canReview) {
        const path = data.reviewStage === "university" ? "/applications/review.html?stage=university" : "/applications/review.html";
        actions.append(detailsLink(path, application.id, "Review application"));
    }
    if (data.canConfirm) addAction("Confirm acceptance", "confirm", "Acceptance confirmed.");
    if (data.canWithdraw) addAction("Withdraw application", "withdraw", "Application withdrawn.");
    if (application.status === "APPROVED") {
        const internships = document.createElement("a");
        internships.href = "/internships/list.html";
        internships.textContent = "View approved internships";
        actions.append(internships);
    }
    actions.hidden = !actions.childElementCount;

    function addAction(label, action, success) {
        const button = document.createElement("button");
        button.type = "button";
        button.textContent = label;
        if (action === "withdraw") button.className = "btn-secondary";
        button.addEventListener("click", async () => {
            if (action === "withdraw" && !window.confirm("Withdraw this application?")) return;
            const buttons = actions.querySelectorAll("button");
            buttons.forEach(control => { control.disabled = true; });
            notice.hidden = true;
            let saved = false;
            try {
                await requestJson("/api/auth/csrf");
                await requestApplication(`${detailUrl}/${action}`, { method: "POST" });
                saved = true;
                const updatedStatus = action === "withdraw" ? "WITHDRAWN" : "STUDENT_CONFIRMED";
                document.dispatchEvent(new CustomEvent("applicationstatuschange", {
                    detail: { id: application.id, status: updatedStatus }
                }));
                renderApplication(container, await getApplication(application.id), success);
            } catch (error) {
                notice.textContent = saved ? `${success} Refresh to load the updated details.` : error.message;
                notice.classList.toggle("notice-error", !saved);
                notice.hidden = false;
            } finally {
                if (!saved) buttons.forEach(control => { control.disabled = false; });
            }
        });
        actions.append(button);
    }
}
