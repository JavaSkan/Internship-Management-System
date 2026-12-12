import { addOption, exampleData, fillForm } from "./page.js";

const data = await exampleData();
for (const organization of data.organizations || []) {
    addOption(document.getElementById("organizationId"), organization.id, organization.name);
}
fillForm(data.formValues);
