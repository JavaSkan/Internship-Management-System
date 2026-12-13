import { requestJson } from "./api.js?v=prototype-1";
import { feedback, livePageData, recordItem, statusLabel } from "./page.js?v=prototype-1";
import { documentDetailsView, documentLink } from "./document-details.js";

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
        if (file.canDelete) actions.push(action("Delete", path + "/delete", true));
        list.append(recordItem(link, [file.currentCv ? "Current CV" : statusLabel(file.type)], actions));
    }
}

async function update(button, path, body) {
    button.disabled = true;
    feedback(body ? "Uploading document…" : "Updating documents…");
    let saved = false;
    try {
        await requestJson("/api/auth/csrf");
        await requestJson(path, { method: "POST", body });
        saved = true;
        if (body) form.reset();
        render(await requestJson("/documents"));
        feedback("Documents updated.");
        document.getElementById("feedback").classList.add("feedback-success");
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
    button.addEventListener("click", () => {
        if (!confirm || window.confirm("Delete this document?")) update(button, path);
    });
    return button;
}

form?.addEventListener("submit", event => {
    event.preventDefault();
    if (form.elements.file.files[0]?.size > 5 * 1024 * 1024) {
        feedback("The PDF must be at most 5 MB.");
        return;
    }
    update(upload, "/documents/upload", new FormData(form));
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
