import { requestJson } from "./api.js?v=prototype-1";
import { detailsLink, renderDetailTextCards, statusLabel } from "./page.js?v=prototype-1";
import { pulseSuccess } from "./motion.js";

export const offerDetailsPath = "/offers/details.html";

export function applicationUrl(offerId) {
    return "/applications/submit.html?" + new URLSearchParams({ offerId });
}

export const offerDetailsView = {
    title: "Internship offer",
    async render(container, id) {
        const offer = await requestJson(`/api/offers/${encodeURIComponent(id)}`);
        renderOffer(container, offer);
    }
};

export function renderOffer(container, offer) {
    const id = offer.id;
    container.innerHTML = `
        <header class="record-heading"><h2></h2><p class="supporting-text"></p><span class="status-chip"></span></header>
        <div class="actions"></div>
        <dl class="record-details"></dl>
        <div class="detail-text-cards"></div>
        <section class="panel offer-management" hidden>
            <h3>Manage offer</h3>
            <div class="actions"></div>
            <details class="destructive-disclosure">
                <summary>Remove offer</summary>
                <div>
                    <p>Offers with applications are archived.</p>
                    <div class="actions">
                        <button type="button" class="btn-danger">Confirm removal</button>
                        <button type="button" class="btn-secondary">Cancel</button>
                    </div>
                </div>
            </details>
        </section>
        <p class="notice" role="status" hidden></p>`;
    container.querySelector("h2").textContent = offer.title;
    container.querySelector(".supporting-text").textContent = [offer.companyName, offer.location].filter(Boolean).join(" · ");
    const status = container.querySelector(".status-chip");
    function showStatus() {
        status.textContent = statusLabel(offer.status);
        status.dataset.status = offer.status;
    }
    showStatus();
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
    const facts = container.querySelector("dl");
    for (const [label, value] of [
        ["Internship type", offer.internshipType === "PFE" ? "Final-year project" : "Internship"],
        ["Dates", [offer.startDate, offer.endDate].filter(Boolean).join(" – ")]
    ]) {
        if (!value) continue;
        const term = document.createElement("dt");
        const description = document.createElement("dd");
        term.textContent = label;
        description.textContent = value;
        facts.append(term, description);
    }
    renderDetailTextCards(container.querySelector(".detail-text-cards"), [["Description", offer.description], ["Requirements", offer.requirements]]);
    if (offer.canManage) {
        const management = container.querySelector(".offer-management");
        management.hidden = false;
        const controls = management.querySelector(".actions");
        const edit = detailsLink("/offers/form.html", id, "Edit offer");
        edit.className = "btn btn-secondary";
        const change = document.createElement("button");
        change.type = "button";
        change.className = "btn-secondary";
        change.textContent = offer.status === "OPEN" ? "Close offer" : "Reopen offer";
        const removal = management.querySelector("details");
        const [remove, cancel] = removal.querySelectorAll("button");
        controls.append(edit, change);
        change.addEventListener("click", () => update(offer.status === "OPEN" ? "close" : "reopen"));
        remove.addEventListener("click", () => update("delete"));
        cancel.addEventListener("click", () => {
            removal.open = false;
            removal.querySelector("summary").focus();
        });

        async function update(action) {
            const notice = container.querySelector("[role=status]");
            change.disabled = remove.disabled = cancel.disabled = true;
            notice.hidden = false;
            notice.classList.remove("notice-error", "feedback-success");
            notice.textContent = action === "delete" ? "Removing offer…" : "Updating offer…";
            try {
                await requestJson("/api/auth/csrf");
                const removing = action === "delete";
                const result = await requestJson(`/api/offers/${encodeURIComponent(id)}/${action}`, {
                    method: "POST", body: removing ? { confirmed: true } : undefined
                });
                if (removing) {
                    management.hidden = true;
                    offer.status = result;
                    notice.textContent = result === "ARCHIVED" ? "Offer archived." : "Offer removed.";
                    notice.tabIndex = -1;
                    notice.focus();
                } else {
                    offer.status = result.status;
                    change.textContent = offer.status === "OPEN" ? "Close offer" : "Reopen offer";
                    notice.textContent = offer.status === "OPEN" ? "Offer reopened." : "Offer closed.";
                }
                showStatus();
                notice.classList.add("feedback-success");
                pulseSuccess(status);
                document.dispatchEvent(new CustomEvent("offerchange", { detail: { id, status: offer.status, removed: removing } }));
            } catch (error) {
                notice.textContent = error.message;
                notice.classList.add("notice-error");
            } finally {
                change.disabled = remove.disabled = cancel.disabled = false;
            }
        }
    }
}
