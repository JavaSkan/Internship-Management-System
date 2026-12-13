import { requestJson } from "./api.js?v=prototype-1";
import { feedback, livePageData, recordItem, statusLabel } from "./page.js?v=prototype-1";
import { documentDetailsView, documentLink } from "./document-details.js";
import { pulseSuccess } from "./motion.js";
import { validatePdfUploads } from "./pdf-upload.js";

const form = document.getElementById("document-upload");
const upload = form?.querySelector('button[type="submit"]');
const list = document.getElementById("documents");

function render(documents) {
    list.replaceChildren();
    document.getElementById("empty").hidden = documents.length > 0;
    for (const file of documents) {
        const path = "/documents/" + encodeURIComponent(file.id);
        const link = documentLink(file);
        const actions = [];
        if (file.type === "CV" && !file.currentCv) actions.push(action("Set as current CV", path + "/select-cv"));
        if (file.canDelete) actions.push(action("Delete document", path + "/delete", true));
        const row = recordItem(link, [file.currentCv ? "Current CV" : statusLabel(file.type)], actions);
        row.dataset.documentId = file.id;
        list.append(row);
    }
}

async function update(button, path, body, waiting, success) {
    const documentId = button.closest("[data-document-id]")?.dataset.documentId;
    button.disabled = true;
    feedback(waiting);
    let saved = false;
    try {
        if (body) await validatePdfUploads(body.getAll("file"));
        await requestJson("/api/auth/csrf");
        await requestJson(path, { method: "POST", body });
        saved = true;
        if (body) form.reset();
        render(await requestJson("/documents"));
        feedback(success);
        document.getElementById("feedback").classList.add("feedback-success");
        const updated = documentId && list.querySelector(`[data-document-id="${CSS.escape(documentId)}"]`);
        if (updated || body) pulseSuccess(updated || upload);
    } catch (error) {
        feedback(saved ? "Documents updated. Reload the page to see the latest list." : error.message);
    } finally {
        button.disabled = false;
    }
}

function action(label, path, confirm = false) {
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = label;
    if (confirm) button.className = "btn-danger document-delete";
    button.addEventListener("click", () => {
        if (confirm && !window.confirm("Delete this document?")) return;
        update(button, path, null, confirm ? "Deleting document…" : "Updating current CV…",
            confirm ? "Document deleted." : "Current CV updated.");
    });
    return button;
}

form?.addEventListener("submit", event => {
    event.preventDefault();
    if (upload.disabled) return;
    update(upload, "/documents/upload", new FormData(form), "Uploading document…", "Document uploaded.");
});

if (form) {
    const { documents } = await livePageData(async () => ({ documents: await requestJson("/documents") }));
    if (documents) {
        render(documents);
        upload.disabled = false;
    }
} else {
    const parameters = new URLSearchParams(location.search);
    await livePageData(async () => {
        await documentDetailsView.render(document.getElementById("document-details"), parameters.get("id"), parameters);
        return {};
    });
}
