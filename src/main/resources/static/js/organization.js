import { exampleData, feedback, fillForm, pendingAction, recordItem, setText } from "./page.js?v=preview-2";
import { isPreview, previewPath, previewRole } from "./shell.js?v=preview-2";
import { requestJson } from "./api.js?v=1";

const data = await exampleData();
fillForm(data.formValues);

const draftKey = "ims-preview-organization:" + previewRole;
const view = document.querySelector('[data-required-record="organization"]');
const form = document.getElementById("organization-form");
const manageReposts = document.getElementById("manage-reposts");
if (manageReposts && !isPreview) {
    requestJson("/universities/own/reposts")
        .then(() => { manageReposts.hidden = false; })
        .catch(() => { /* The action is available only to the signed-in university administrator. */ });
}

function showOrganization(organization) {
    view.dataset.hasRecord = "true";
    document.getElementById("empty").hidden = true;
    for (const field of ["name", "type", "description"]) setText(field, organization[field]);
}

if (view && data.organization) {
    let organization = data.organization;
    if (isPreview) {
        try {
            const draft = JSON.parse(sessionStorage.getItem(draftKey));
            if (draft?.name && draft.type) organization = draft;
        } catch {
            // The built-in sample is still available when tab storage is disabled.
        }
    }
    showOrganization(organization);
}

if (form) {
    if (isPreview) feedback(data.errorMessage || "Try creating an organization in this preview. Your entry stays in this tab.");
    form.addEventListener("submit", event => {
        event.preventDefault();
        if (!isPreview) {
            feedback("Live organization creation is currently unavailable. Open the role preview to try the form with sample data.");
            return;
        }
        if (previewRole !== "COMPANY_ADMIN" && previewRole !== "UNIVERSITY_ADMIN") {
            feedback("Choose Company administrator or University administrator in the preview bar.");
            return;
        }
        const fields = new FormData(form);
        const name = fields.get("name").trim();
        if (!name) {
            feedback("Enter an organization name.");
            return;
        }
        if (data.fieldErrors?.name && name === data.formValues?.name) {
            feedback(data.fieldErrors.name);
            return;
        }
        try {
            sessionStorage.setItem(draftKey, JSON.stringify({
                name,
                type: previewRole === "UNIVERSITY_ADMIN" ? "University" : "Company",
                description: fields.get("description").trim()
            }));
        } catch {
            feedback("This browser is blocking tab storage, so the mock organization could not be saved.");
            return;
        }
        location.assign(previewPath("/organizations/details.html?state=populated"));
    });
    form.querySelector('button[type="submit"]').disabled = false;
}
for (const member of data.members || []) {
    document.getElementById("empty").hidden = true;
    document.getElementById("members").append(recordItem(member.name, [member.accountType, member.email],
        [pendingAction("Approve"), pendingAction("Reject")]));
}
for (const successor of data.successors || []) {
    document.getElementById("empty").hidden = true;
    document.getElementById("successors").append(recordItem(successor.name, [successor.status]));
}
