import { addOption, detailsLink, exampleData, fillForm, recordItem, setText } from "./page.js?v=preview-2";
import { previewPath, previewRole } from "./shell.js?v=preview-2";

const data = await exampleData();
fillForm(data.formValues);
const search = document.querySelector("form[role=search]");
if (search) {
    const criteria = new URLSearchParams(location.search);
    if (data.workModes) {
        const mode = document.getElementById("mode");
        document.getElementById("work-mode-filter").hidden = false;
        mode.disabled = false;
        for (const name of data.workModes) addOption(mode, name, name);
        mode.value = criteria.get("mode") || "";
    }
    fillForm({ q: criteria.get("q") || "", location: criteria.get("location") || "" });
    for (const name of ["state", "role"]) {
        if (!criteria.has(name)) continue;
        const field = document.createElement("input");
        field.type = "hidden";
        field.name = name;
        field.value = criteria.get(name);
        search.append(field);
    }
    const offers = data.offers || [];
    const heading = document.getElementById("offers-heading");
    const empty = document.getElementById("empty");
    if (previewRole === "COMPANY_RECRUITER") {
        heading.textContent = "Assigned offers";
        empty.textContent = "No assigned offers found.";
    }
    if (previewRole === "COMPANY_ADMIN") {
        heading.textContent = "Company offers";
        empty.textContent = "No company offers found.";
    }
    const publish = document.getElementById("publish-offer");
    publish.hidden = !data.canPublish;
    publish.href = previewPath("/offers/form.html");
    document.getElementById("empty").hidden = offers.length > 0;
    for (const offer of offers) {
        const title = offer.id == null ? offer.title : detailsLink("/offers/details.html", offer.id, offer.title);
        document.getElementById("offers").append(recordItem(title, [
            offer.companyName, offer.location, offer.workMode, offer.deadline && "Apply by " + offer.deadline
        ]));
    }
}
if (data.offer) {
    for (const field of ["title", "companyName", "location", "status", "description", "deadline"]) {
        setText(field, data.offer[field]);
    }
    const apply = document.getElementById("apply");
    apply.hidden = !data.canApply;
    apply.href = previewPath("/applications/submit.html?" + new URLSearchParams({ offerId: data.offer.id }));
}
