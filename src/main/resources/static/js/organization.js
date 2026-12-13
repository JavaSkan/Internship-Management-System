import { feedback, fillForm, livePageData, recordItem, setText, unavailableAction } from "./page.js?v=prototype-1";
import { requestJson } from "./api.js?v=prototype-1";
import { confirmAccountDeletion } from "./account-deletion.js?v=sd20-1";

const view = document.querySelector('[data-required-record="organization"]');
const form = document.getElementById("organization-form");
const editing = new URLSearchParams(location.search).get("mode") === "edit";
const members = document.getElementById("members");
const directory = document.getElementById("member-directory");
const successors = document.getElementById("successors");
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
        return { canCreate: account.accessLevel === "ORGANIZATION_CREATION" };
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
    for (const field of ["name", "type", "description"]) setText(field, organization[field]);
}

if (view && data.organization) {
    showOrganization(data.organization);
    document.getElementById("manage-reposts").hidden = data.organization.type !== "University";
    document.getElementById("close-organization").append(unavailableAction("Close organization", "M3"));
} else if (view?.dataset.loadState === "ready") {
    document.getElementById("empty").hidden = false;
    document.getElementById("create-organization").hidden = false;
}

if (form) {
    const button = form.querySelector('button[type="submit"]');
    if (editing) {
        setText("organization-form-title", "Edit organization");
        form.querySelector('button[type="submit"]').textContent = "Save organization";
    }
    form.addEventListener("submit", async event => {
        event.preventDefault();
        const fields = new FormData(form);
        const name = fields.get("name").trim();
        if (!name) {
            feedback("Enter an organization name.");
            return;
        }
        if (button.disabled) return;
        button.disabled = true;
        try {
            await post("/organizations/" + (editing ? "edit" : "create"),
                { name, description: fields.get("description").trim() });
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

for (const member of data.members || []) {
    document.getElementById("empty").hidden = true;
    const row = recordItem(member.name, [member.accountType, member.email], [["Approve", "ACTIVE"], ["Reject", "REJECTED"]].map(([label, decision]) => action(label, async () => {
            await post("/organizations/member-requests/" + encodeURIComponent(member.id), { decision });
            removeDecidedRow(row, members, "Decision saved.");
        })));
    if (member.id) row.dataset.memberId = member.id;
    members.append(row);
}
if (directory && data.organizationMembers) {
    document.getElementById("directory-section").hidden = false;
    const emptyDirectory = document.getElementById("directory-empty");
    emptyDirectory.hidden = data.organizationMembers.length > 0;
    for (const member of data.organizationMembers) {
        const row = recordItem(member.name, [member.accountType, member.email, member.status],
            [action("Delete account", async () => {
                feedback("");
                const status = await confirmAccountDeletion(member.id,
                    `Permanently delete the IMS account for ${member.name} (${member.email})? This cannot be undone.`);
                if (!status) return;

                row.remove();
                emptyDirectory.hidden = directory.children.length > 0;
                members.querySelector(`[data-member-id="${CSS.escape(member.id)}"]`)?.remove();
                document.getElementById("empty").hidden = members.children.length > 0;
                feedback(status === "PENDING"
                    ? `The account for ${member.name} is disabled while file deletion completes.`
                    : `The account for ${member.name} was deleted.`);
            })]);
        directory.append(row);
    }
}
for (const successor of data.successors || []) {
    document.getElementById("empty").hidden = true;
    const controls = [];
    if (successor.universityCandidate) controls.push(action("Reject", async () => {
        await post("/organizations/successors/" + encodeURIComponent(successor.id), { action: "REJECT" });
        removeDecidedRow(row, successors, "Decision saved.");
    }));
    const row = recordItem(successor.name, [successor.email], controls);
    successors.append(row);
}
