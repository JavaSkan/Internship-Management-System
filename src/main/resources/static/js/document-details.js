import { requestJson } from "./api.js?v=prototype-1";
import { detailsLink, statusChip } from "./page.js?v=prototype-1";
import { getApplication } from "./application-details.js";

export const documentDetailsPath = "/documents/details.html";

export function documentLink(file, applicationId) {
    const path = applicationId == null ? documentDetailsPath : `${documentDetailsPath}?${new URLSearchParams({ applicationId })}`;
    return detailsLink(path, file.id, file.fileName);
}

export const documentDetailsView = {
    title: "Document details",
    async render(container, id, parameters) {
        const applicationId = parameters.get("applicationId");
        const application = /^\d+$/.test(applicationId ?? "") ? await getApplication(applicationId) : null;
        const files = application ? application.submittedDocuments : await requestJson("/documents");
        const file = files.find(item => String(item.id) === String(id));
        if (!file) throw new Error("This document is no longer available.");
        const identifier = encodeURIComponent(id);
        container.innerHTML = `<header class="record-heading"><h2></h2></header><div class="actions"><a class="btn" target="_blank" rel="noopener"></a></div>`;
        container.querySelector("h2").textContent = file.fileName;
        const chip = statusChip(file.type);
        if (file.currentCv) chip.textContent = "Current CV";
        else if (file.type === "CV") chip.textContent = "CV";
        container.querySelector("header").append(chip);
        const pdf = container.querySelector("a");
        pdf.textContent = application ? "Download PDF" : "Open PDF in new tab";
        pdf.href = application ? `/api/applications/${encodeURIComponent(applicationId)}/documents/${identifier}` : `/documents/${identifier}/view`;
    }
};
