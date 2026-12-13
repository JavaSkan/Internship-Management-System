import { requestJson } from "./api.js?v=prototype-1";
import { detailsLink, statusLabel } from "./page.js?v=prototype-1";

export const offerDetailsPath = "/offers/details.html";

export function applicationUrl(offerId) {
    return "/applications/submit.html?" + new URLSearchParams({ offerId });
}

export const offerDetailsView = {
    title: "Internship offer",
    async render(container, id) {
        const offer = await requestJson(`/api/offers/${encodeURIComponent(id)}`);
        container.innerHTML = `
            <header class="record-heading"><h2></h2><p class="supporting-text"></p><span class="status-chip"></span></header>
            <div class="actions"></div>
            <dl class="record-details"></dl>`;
        container.querySelector("h2").textContent = offer.title;
        container.querySelector(".supporting-text").textContent = [offer.companyName, offer.location].filter(Boolean).join(" · ");
        container.querySelector(".status-chip").textContent = statusLabel(offer.status);
        const actions = container.querySelector(".actions");
        if (offer.canApply) {
            const apply = document.createElement("a");
            apply.href = applicationUrl(id);
            apply.className = "btn";
            apply.textContent = "Apply";
            actions.append(apply);
        }
        if (offer.canFollow && offer.companyId != null) {
            actions.append(detailsLink("/companies/details.html", offer.companyId, "View company"));
        }
        for (const [label, value] of [
            ["Internship type", offer.internshipType === "PFE" ? "Final-year project" : "Internship"],
            ["Dates", `${offer.startDate} – ${offer.endDate}`],
            ["Description", offer.description],
            ["Requirements", offer.requirements]
        ]) {
            if (!value) continue;
            const term = document.createElement("dt");
            const description = document.createElement("dd");
            term.textContent = label;
            description.textContent = value;
            container.querySelector("dl").append(term, description);
        }
    }
};
