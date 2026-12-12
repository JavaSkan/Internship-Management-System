import { addOption, detailsLink, exampleData, fillForm, pendingAction, setText } from "./page.js";

const data = await exampleData();
const list = document.getElementById("applications");
if (list) {
    const applications = data.applications || [];
    document.getElementById("empty").hidden = applications.length > 0;
    for (const application of applications) {
        const row = document.createElement("li");
        row.append(detailsLink("/applications/details.html", application.id, application.offerTitle),
            " · " + application.companyName + " · " + application.status);
        list.append(row);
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
    const stage = data.reviewStage || new URLSearchParams(location.search).get("stage");
    if (stage === "university") {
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
    for (const name of ["offerTitle", "companyName", "studentName", "status"]) setText(name, data.application[name]);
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
