import { requestJson } from "./api.js?v=prototype-1";
import { detailsLink, renderDetailTextCards, statusLabel } from "./page.js?v=prototype-1";

export const internshipDetailsPath = "/internships/details.html";

export function getInternship(id) {
    return requestJson(`/api/internships/${encodeURIComponent(id)}`);
}

export const internshipDetailsView = {
    title: "Internship details",
    async render(container, id) { renderInternship(container, await getInternship(id)); }
};

export function renderInternship(container, details, message = "") {
    const internship = details.internship;
    container.innerHTML = `
        <header class="record-heading"><h2></h2><p class="supporting-text"></p><span class="status-chip"></span></header>
        <p class="notice" role="status" hidden></p>
        <dl class="record-details"></dl>
        <div class="detail-text-cards"></div>
        <div class="actions"></div>
        <details class="panel" hidden><summary>Cancel internship</summary>
            <form class="form-grid" method="dialog">
                <label class="field">Cancellation reason<textarea name="reason" rows="4" required></textarea></label>
                <div><button class="btn-danger" type="submit">Cancel internship</button></div>
            </form>
        </details>`;
    container.querySelector("h2").textContent = internship.offerTitle || "Internship";
    container.querySelector(".supporting-text").textContent = [internship.companyName, internship.studentName].filter(Boolean).join(" · ");
    const status = container.querySelector(".status-chip");
    status.textContent = statusLabel(internship.status);
    status.dataset.status = internship.status;
    const notice = container.querySelector("[role=status]");
    notice.textContent = message;
    notice.hidden = !message;
    const fields = container.querySelector("dl");
    for (const [label, value] of [["Start date", internship.startDate], ["End date", internship.endDate]]) {
        if (!value) continue;
        const term = document.createElement("dt");
        const description = document.createElement("dd");
        term.textContent = label;
        description.textContent = value;
        fields.append(term, description);
    }
    fields.hidden = !fields.childElementCount;
    renderDetailTextCards(container.querySelector(".detail-text-cards"), [["Subject", details.subject], ["Cancellation reason", details.cancellationReason]]);
    if (internship.applicationId) {
        container.querySelector(".actions").append(detailsLink("/applications/details.html", internship.applicationId, "View approved application"));
    }
    if (!details.canCancel) return;

    const form = container.querySelector("form");
    const button = form.querySelector("button");
    const formNotice = document.createElement("p");
    formNotice.setAttribute("role", "status");
    formNotice.hidden = true;
    form.append(formNotice);
    form.closest("details").hidden = false;
    form.addEventListener("submit", async event => {
        event.preventDefault();
        const reason = form.elements.reason.value.trim();
        if (!reason) {
            formNotice.textContent = "Enter a cancellation reason.";
            formNotice.hidden = false;
            return;
        }
        if (!window.confirm("Cancel this internship?")) return;
        button.disabled = true;
        formNotice.hidden = false;
        formNotice.textContent = "Cancelling internship…";
        let saved = false;
        try {
            await requestJson("/api/auth/csrf");
            await requestJson(`/api/internships/${encodeURIComponent(internship.id)}/cancel`, { method: "POST", body: { reason } });
            saved = true;
            document.dispatchEvent(new CustomEvent("internshipchange", { detail: { id: internship.id, status: "CANCELLED" } }));
            renderInternship(container, { ...details, internship: { ...internship, status: "CANCELLED" },
                cancellationReason: reason, canCancel: false }, "Internship cancelled.");
        } catch (error) {
            formNotice.textContent = error.message;
        } finally {
            if (!saved) button.disabled = false;
        }
    });
}
