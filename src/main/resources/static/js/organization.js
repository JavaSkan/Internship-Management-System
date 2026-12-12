import { exampleData, fillForm, pendingAction, setText } from "./page.js";

const data = await exampleData();
fillForm(data.formValues);
if (data.organization) {
    document.getElementById("empty").hidden = true;
    for (const field of ["name", "type", "description"]) setText(field, data.organization[field]);
}
for (const member of data.members || []) {
    document.getElementById("empty").hidden = true;
    const row = document.createElement("li");
    row.append(member.name + " · " + member.accountType + " · " + member.email + " ",
        pendingAction("Approve"), " ", pendingAction("Reject"));
    document.getElementById("members").append(row);
}
