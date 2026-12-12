import { detailsLink, exampleData, feedback, livePageData, recordItem, setText, statusLabel } from "./page.js?v=preview-2";
import { isPreview } from "./shell.js?v=preview-2";
import { requestJson } from "./api.js?v=1";

const base = "/api/internships";
const params = new URLSearchParams(location.search);
const list = document.getElementById("internships");
const form = document.getElementById("internship-cancellation");
const id = params.get("id");
const eligibleOnly = params.get("eligibleOnly") === "true";
const detailUrl = id ? base + "/" + encodeURIComponent(id) : null;

const data = isPreview ? await exampleData() : await livePageData(() => {
    if (list) return requestJson(base + (eligibleOnly ? "?eligibleOnly=true" : ""));
    return detailUrl ? requestJson(detailUrl) : {};
});

if (list) {
    const filter = document.getElementById("internship-filter");
    filter.hidden = !data.canManage;
    if (eligibleOnly) {
        filter.href = "/internships/list.html";
        filter.textContent = "View all internships";
        setText("empty", "None of your assigned internships are eligible for cancellation.");
    }
    for (const internship of data.internships || []) {
        document.getElementById("empty").hidden = true;
        const dates = [internship.startDate, internship.endDate].filter(Boolean).join(" – ");
        const link = detailsLink("/internships/details.html", internship.id, internship.offerTitle || "Internship " + internship.id);
        list.append(recordItem(link, [internship.companyName, dates, statusLabel(internship.status)]));
    }
}

function renderDetails(details) {
    const internship = details.internship;
    for (const key of ["offerTitle", "companyName", "studentName", "startDate", "endDate"]) {
        setText(key, internship[key]);
    }
    setText("status", statusLabel(internship.status));
    const reason = document.getElementById("cancellation-reason");
    reason.hidden = !details.cancellationReason;
    if (details.cancellationReason) reason.textContent = "Cancellation reason: " + details.cancellationReason;
    const link = document.getElementById("application-link");
    if (internship.applicationId) {
        link.hidden = false;
        link.href = detailsLink("/applications/details.html", internship.applicationId, "").href;
    }
    form.hidden = isPreview || !details.canCancel;
}

if (data.internship) renderDetails(data);

if (form && !isPreview && detailUrl) {
    form.addEventListener("submit", async event => {
        event.preventDefault();
        const reason = new FormData(form).get("reason").trim();
        if (!reason) {
            feedback("Enter a cancellation reason.");
            return;
        }
        const button = form.querySelector("button");
        button.disabled = true;
        feedback("");
        try {
            await requestJson(detailUrl + "/cancel", { method: "POST", body: { reason } });
            form.hidden = true;
            feedback("Internship cancelled.");
            try {
                renderDetails(await requestJson(detailUrl));
            } catch {
                feedback("Internship cancelled. Reload the page to see the updated record.");
            }
        } catch (error) {
            feedback(error.message);
        } finally {
            button.disabled = false;
        }
    });
}
