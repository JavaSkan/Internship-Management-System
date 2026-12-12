import { addOption, detailsLink, exampleData, fillForm, pendingAction, setText, statusLabel } from "./page.js";
import { previewPath, previewRole } from "./shell.js";

const data = await exampleData();
const stageParam = new URLSearchParams(location.search).get("stage");
const list = document.getElementById("applications");
if (list) {
    const approvals = stageParam === "university";
    const showStudent = approvals || previewRole === "COMPANY_RECRUITER";
    const applications = data.applications || [];
    const empty = document.getElementById("empty");
    if (approvals) {
        setText("applications-heading", "University approvals");
        empty.textContent = "No applications are awaiting university approval.";
    } else if (showStudent) {
        empty.textContent = "No applications for your assigned offers.";
    }
    document.getElementById("browse-offers").hidden = showStudent;
    const partyLabel = showStudent ? "Student" : "Company";
    setText("application-party", partyLabel);
    empty.hidden = applications.length > 0;
    list.closest("table").hidden = applications.length === 0;
    for (const application of applications) {
        const link = approvals
            ? detailsLink("/applications/review.html?stage=university", application.id, application.offerTitle)
            : detailsLink("/applications/details.html", application.id, application.offerTitle);
        const row = list.insertRow();
        row.setAttribute("role", "row");
        for (const [label, value] of [
            ["Internship", link],
            [partyLabel, showStudent ? application.studentName : application.companyName],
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
const cv = document.getElementById("cvId");
if (cv) {
    if (data.offer) setText("offer-description", data.offer.title + " · " + data.offer.companyName);
    for (const file of data.cvs || []) addOption(cv, file.id, file.fileName);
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
}
const decision = document.getElementById("decision");
if (decision) {
    const stage = data.reviewStage || stageParam;
    if (stage === "university") {
        const back = document.querySelector('a[href^="/applications/list.html"]');
        back.href = previewPath("/applications/list.html?stage=university");
        back.textContent = "Back to approvals";
        decision.options[1].value = "APPROVE";
        decision.options[1].textContent = "Approve application";
    }
    if (data.application) {
        setText("review-summary", [data.application.offerTitle, data.application.studentName,
            data.application.companyName, data.application.status].join(" · "));
    }
}
const actions = document.getElementById("application-actions");
if (actions && data.application) {
    for (const name of ["offerTitle", "companyName", "studentName"]) setText(name, data.application[name]);
    setText("status", statusLabel(data.application.status));
    setText("decisionReason", data.decisionReason);
    for (const file of data.submittedDocuments || []) {
        const item = document.createElement("li");
        item.textContent = file.fileName;
        document.getElementById("documents").append(item);
    }
    if (data.canReview) actions.append(detailsLink("/applications/review.html", data.application.id, "Review application"));
    if (data.canConfirm) actions.append(pendingAction("Confirm acceptance"));
    if (data.canWithdraw) actions.append(pendingAction("Withdraw application"));
}
fillForm(data.formValues);
