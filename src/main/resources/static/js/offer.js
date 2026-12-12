import { addOption, detailsLink, exampleData, fillForm, setText } from "./page.js";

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
    if (criteria.has("state")) {
        const state = document.createElement("input");
        state.type = "hidden";
        state.name = "state";
        state.value = criteria.get("state");
        search.append(state);
    }
    const offers = data.offers || [];
    document.getElementById("empty").hidden = offers.length > 0;
    for (const offer of offers) {
        const item = document.createElement("li");
        item.append(offer.id == null ? offer.title : detailsLink("/offers/details.html", offer.id, offer.title),
            " · " + offer.companyName + " · " + offer.location);
        if (offer.workMode) item.append(" · " + offer.workMode);
        if (offer.deadline) item.append(" · Apply by " + offer.deadline);
        document.getElementById("offers").append(item);
    }
}
if (data.offer) {
    for (const field of ["title", "companyName", "location", "status", "description", "deadline"]) {
        setText(field, data.offer[field]);
    }
    const apply = document.getElementById("apply");
    apply.hidden = !data.canApply;
    apply.search = new URLSearchParams({ offerId: data.offer.id, state: data.previewState });
}
