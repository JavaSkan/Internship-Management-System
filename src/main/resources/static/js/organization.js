import { exampleData, fillForm, pendingAction, recordItem, setText } from "./page.js";

const data = await exampleData();
fillForm(data.formValues);
if (data.organization) {
    document.getElementById("empty").hidden = true;
    for (const field of ["name", "type", "description"]) setText(field, data.organization[field]);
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
