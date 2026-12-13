import { feedback, fillForm, livePageData, recordItem, setText, showPageVariant, statusLabel } from "./page.js?v=prototype-1";
import { requestJson } from "./api.js?v=prototype-1";
import { confirmAccountDeletion } from "./account-deletion.js?v=sd20-1";
import { pulseSuccess } from "./motion.js";

const view = document.querySelector('[data-required-record="organization"]');
const form = document.getElementById("organization-form");
const editing = new URLSearchParams(location.search).get("mode") === "edit";
const members = document.getElementById("members");
const directory = document.getElementById("member-directory");
const successors = document.getElementById("successors");
if (form) {
    showPageVariant("organization-form-title", editing ? "Edit organization" : undefined);
    document.title = document.getElementById("organization-form-title").textContent + " | IMS";
}
const data = await livePageData(async () => {
    if (members) {
        const [pending, organizationMembers] = await Promise.all([
            requestJson("/organizations/member-requests"), requestJson("/organizations/members")
        ]);
        return { members: pending, organizationMembers };
    }
    if (successors) return { successors: await requestJson("/organizations/successors") };
    if (view || editing) return requestJson("/organizations/data");
    if (form) {
        const account = await requestJson("/api/auth/me");
        return { canCreate: account.accessLevel === "ORGANIZATION_CREATION", isCompany: account.userType === "COMPANY_ADMIN" };
    }
    return {};
});
if (editing) fillForm(data.organization);

async function post(url, body) {
    await requestJson("/api/auth/csrf");
    return requestJson(url, { method: "POST", body });
}

function action(label, handler) {
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = label;
    button.addEventListener("click", async () => {
        button.disabled = true;
        feedback("");
        try {
            await handler();
        } catch (error) {
            feedback(error.message);
        } finally {
            button.disabled = false;
        }
    });
    return button;
}
function showOrganization(organization) {
    view.dataset.hasRecord = "true";
    document.getElementById("empty").hidden = true;
    for (const field of ["name", "type", "description", "industry", "address", "email", "phoneNumber", "website"]) {
        setText(field, organization[field]);
        if (field === "industry" && organization.type !== "Company") {
            const cell = document.getElementById(field);
            cell.hidden = cell.previousElementSibling.hidden = true;
        }
    }
}

if (view && data.organization) {
    showOrganization(data.organization);
    document.getElementById("manage-reposts").hidden = data.organization.type !== "University";
    const close = action("Close organization", async () => {
        if (!window.confirm(`Permanently close ${data.organization.name}? This affects its members and offers.`)) return;
        feedback("Closing organization…");
        const result = await post("/organizations/delete", { confirmed: true });
        if (result.closed) location.replace("/accounts/login.html?organizationClosed=true");
        else feedback("Closure is waiting for member file deletion. Try again once the cleanup finishes.");
    });
    close.className = "btn-danger";
    document.getElementById("close-organization").append(close);
} else if (view?.dataset.loadState === "ready") {
    document.getElementById("empty").hidden = false;
    document.getElementById("create-organization").hidden = false;
}

if (form) {
    const button = form.querySelector('button[type="submit"]');
    const company = editing ? data.organization?.type === "Company" : data.isCompany === true;
    document.getElementById("organization-industry").hidden = form.elements.industry.disabled = !company;
    if (editing) {
        button.textContent = "Save organization";
    }
    form.addEventListener("submit", async event => {
        event.preventDefault();
        const fields = Object.fromEntries(Array.from(new FormData(form), ([key, value]) => [key, value.trim()]));
        if (!fields.name) {
            feedback("Enter an organization name.");
            return;
        }
        if (button.disabled) return;
        button.disabled = true;
        feedback(editing ? "Saving organization…" : "Creating organization…");
        try {
            await post("/organizations/" + (editing ? "edit" : "create"), fields);
            location.assign("/organizations/details.html");
        } catch (error) {
            feedback(error.message);
            button.disabled = false;
        }
    });
    const available = editing ? Boolean(data.organization) : data.canCreate === true;
    form.hidden = button.disabled = !available;
    if (data.canCreate === false) feedback("Organization creation is available to new company and university administrators.");
}

function removeDecidedRow(row, list, message) {
    row.remove();
    document.getElementById("empty").hidden = list.children.length > 0;
    feedback(message);
}

if (data.members) document.getElementById("empty").hidden = data.members.length > 0;
for (const member of data.members || []) {
    const row = recordItem(member.name, [member.accountType, member.email], [["Approve", "ACTIVE"], ["Reject", "REJECTED"]].map(([label, decision]) => action(label, async () => {
            feedback(label === "Approve" ? "Approving member…" : "Rejecting member…");
            await post("/organizations/member-requests/" + encodeURIComponent(member.id), { decision });
            removeDecidedRow(row, members, "Decision saved.");
            const status = directory?.querySelector(`[data-member-id="${CSS.escape(member.id)}"] .member-status`);
            if (status) {
                status.textContent = statusLabel(decision);
                pulseSuccess(status);
            }
        })));
    if (member.id) row.dataset.memberId = member.id;
    members.append(row);
}
if (directory && data.organizationMembers) {
    document.getElementById("directory-section").hidden = false;
    const emptyDirectory = document.getElementById("directory-empty");
    emptyDirectory.hidden = data.organizationMembers.length > 0;
    for (const member of data.organizationMembers) {
        const remove = action("Delete account", async () => {
            feedback("Checking whether this account can be deleted…");
            const deletionStatus = await confirmAccountDeletion(member.id,
                `Permanently delete the IMS account for ${member.name} (${member.email})? This cannot be undone.`,
                () => feedback("Deleting account…"));
            if (!deletionStatus) {
                feedback("");
                return;
            }
            row.remove();
            members.querySelector(`[data-member-id="${CSS.escape(member.id)}"]`)?.remove();
            document.getElementById("empty").hidden = members.children.length > 0;
            emptyDirectory.hidden = directory.children.length > 0;
            feedback(deletionStatus === "PENDING"
                ? `The account for ${member.name} is disabled while file deletion completes.`
                : `The account for ${member.name} was deleted.`);
        });
        remove.className = "btn-danger";
        remove.setAttribute("aria-label", `Delete account for ${member.name}`);
        const status = document.createElement("span");
        status.className = "status-chip member-status";
        status.textContent = statusLabel(member.status);
        const row = recordItem(member.name, [statusLabel(member.accountType), member.email], [status, remove]);
        row.dataset.memberId = member.id;
        directory.append(row);
    }
}
if (data.successors) document.getElementById("empty").hidden = data.successors.length > 0;
for (const successor of data.successors || []) {
    const controls = [action(successor.universityCandidate ? "Accept transfer" : "Transfer administration", async () => {
        if (!window.confirm(`Transfer administration to ${successor.name}? Your current administrator account will be deleted.`)) return;
        feedback("Transferring administration…");
        const result = await post("/organizations/successors/" + encodeURIComponent(successor.id),
            { action: successor.universityCandidate ? "ACCEPT" : "CONFIRM" });
        if (result.transferred) location.replace("/accounts/login.html?administrationTransferred=true");
    })];
    if (successor.universityCandidate) controls.push(action("Reject", async () => {
        await post("/organizations/successors/" + encodeURIComponent(successor.id), { action: "REJECT" });
        removeDecidedRow(row, successors, "Decision saved.");
    }));
    const row = recordItem(successor.name, [successor.email], controls);
    successors.append(row);
}
