import { detailsLink, livePageData, recordItem, setText, statusLabel } from "./page.js?v=prototype-1";
import { requestJson } from "./api.js?v=prototype-1";
import { getInternship, internshipDetailsPath, renderInternship } from "./internship-details.js";

const params = new URLSearchParams(location.search);
const list = document.getElementById("internships");
const id = params.get("id");
const eligibleOnly = params.get("eligibleOnly") === "true";
const data = await livePageData(() => {
    if (list) return requestJson("/api/internships" + (eligibleOnly ? "?eligibleOnly=true" : ""));
    return /^\d+$/.test(id ?? "") ? getInternship(id) : {};
});

if (list) {
    const filter = document.getElementById("internship-filter");
    const empty = document.getElementById("empty");
    filter.hidden = !data.canManage;
    if (eligibleOnly) {
        filter.href = "/internships/list.html";
        filter.textContent = "View all internships";
        setText("empty", "None of your assigned internships are eligible for cancellation.");
    }
    for (const internship of data.internships ?? []) {
        const dates = [internship.startDate, internship.endDate].filter(Boolean).join(" – ");
        const link = detailsLink(internshipDetailsPath, internship.id, internship.offerTitle || `Internship ${internship.id}`);
        const status = document.createElement("span");
        status.className = "status-chip";
        status.dataset.status = internship.status;
        status.textContent = statusLabel(internship.status);
        const row = recordItem(link, [internship.companyName, dates], [status]);
        row.dataset.internshipId = internship.id;
        list.append(row);
    }
    empty.hidden = !data.internships || list.childElementCount > 0;
    document.addEventListener("internshipchange", ({ detail }) => {
        const row = list.querySelector(`[data-internship-id="${CSS.escape(String(detail.id))}"]`);
        if (!row) return;
        if (eligibleOnly) {
            row.remove();
            empty.hidden = list.childElementCount > 0;
        } else {
            const status = row.querySelector(".status-chip");
            status.textContent = statusLabel(detail.status);
            status.dataset.status = detail.status;
        }
    });
} else if (data.internship) renderInternship(document.getElementById("internship-details"), data);
