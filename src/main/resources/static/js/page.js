import { isPreview, previewPath, previewRole } from "./shell.js?v=preview-2";
import { browserPreview } from "./mock-preview.js?v=preview-2";

const main = document.getElementById("main-content");
const isWorkspace = document.body.dataset.layout === "workspace";

export function feedback(message) {
    const output = document.getElementById("feedback");
    output.textContent = message;
    output.hidden = !message;
}

export function pendingAction(label) {
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = label;
    button.addEventListener("click", () => feedback("This action will be available when its API is connected."));
    return button;
}

for (const form of document.querySelectorAll("form[data-pending]")) {
    form.addEventListener("submit", event => {
        event.preventDefault();
        feedback("This action will be available when its API is connected.");
    });
}

export function setText(id, value) {
    document.getElementById(id).textContent = value ?? "—";
}

export function addOption(select, value, text) {
    select.add(new Option(text, String(value)));
}

export function detailsLink(path, id, text) {
    const url = new URL(path, location.origin);
    url.searchParams.set("id", id);
    const link = document.createElement("a");
    link.href = previewPath(url.pathname + url.search);
    link.textContent = text;
    return link;
}

export function statusLabel(status) {
    if (typeof status !== "string" || !/^[A-Z_]+$/.test(status)) return status;
    return status[0] + status.slice(1).toLowerCase().replaceAll("_", " ");
}

export function recordItem(title, metadata = [], actions = []) {
    const row = document.createElement("li");
    const summary = document.createElement("div");
    summary.className = "record-summary";
    if (typeof title === "string") {
        const name = document.createElement("strong");
        name.textContent = title;
        summary.append(name);
    } else {
        summary.append(title);
    }
    const details = metadata.filter(Boolean);
    if (details.length) {
        const description = document.createElement("p");
        description.textContent = details.join(" · ");
        summary.append(description);
    }
    row.append(summary);
    if (actions.length) {
        const controls = document.createElement("div");
        controls.className = "actions";
        controls.append(...actions);
        row.append(controls);
    }
    return row;
}

function pageStatus(message, type, retry = false) {
    main.dataset.loadState = type;
    let status = document.getElementById("page-status");
    if (!status) {
        status = document.createElement("div");
        status.id = "page-status";
        status.setAttribute("role", "status");
        main.querySelector("h1").after(status);
    }
    status.className = "page-state notice" + (type === "error" ? " notice-error" : "");
    status.hidden = !message;
    const text = document.createElement("p");
    text.textContent = message;
    status.replaceChildren(text);
    if (retry) {
        const button = document.createElement("button");
        button.type = "button";
        button.textContent = "Retry";
        button.addEventListener("click", () => location.reload());
        status.append(button);
    }
}

function showRecord(data) {
    const requiredRecord = main.dataset.requiredRecord;
    if (!requiredRecord) return;
    const found = Boolean(data[requiredRecord]);
    main.dataset.hasRecord = String(found);
    if (!found && !document.getElementById("empty")) {
        pageStatus(main.dataset.emptyMessage, "empty");
    }
}

export async function livePageData(load) {
    main.setAttribute("aria-busy", "true");
    pageStatus("Loading…", "loading");
    try {
        const data = await load();
        pageStatus("", "ready");
        showRecord(data);
        return data;
    } catch (error) {
        pageStatus(error.message || "Could not load this page’s data.", "error", true);
        return {};
    } finally {
        main.removeAttribute("aria-busy");
    }
}

async function fetchPreview(query) {
    if (query.get("state") !== "load-error") {
        try {
            const response = await fetch("/api/preview?" + query, { headers: { Accept: "application/json" } });
            if (response.ok) {
                const data = await response.json();
                if (data?.previewView === query.get("view") && data.previewState === query.get("state")
                        && data.previewRole === query.get("role")) return data;
            }
        } catch {
            // The bundled fixtures also work without a matching test endpoint.
        }
    }
    return browserPreview(query);
}

export async function exampleData() {
    const query = new URLSearchParams(location.search);
    if (!isPreview) {
        if (isWorkspace) pageStatus("Live data is currently unavailable for this page.", "unavailable");
        return {};
    }
    query.set("view", location.pathname.slice(1).replace(/\.html$/, ""));
    query.set("role", previewRole);
    if (isWorkspace) {
        main.setAttribute("aria-busy", "true");
        pageStatus("Loading…", "loading");
    }
    try {
        const data = await fetchPreview(query);
        if (isWorkspace) {
            pageStatus("", "ready");
            showRecord(data);
        }
        feedback(data.errorMessage || "");
        for (const [name, message] of Object.entries(data.fieldErrors || {})) {
            const field = document.getElementById(name);
            const error = document.getElementById(name + "-error");
            if (field && error) {
                field.setAttribute("aria-invalid", "true");
                error.textContent = message;
            }
        }
        return data;
    } catch {
        if (isWorkspace) pageStatus("Could not load this page’s data.", "error", true);
        else feedback("Could not load the mock preview.");
        return {};
    } finally {
        if (isWorkspace) main.removeAttribute("aria-busy");
    }
}

export function fillForm(values = {}) {
    for (const [name, value] of Object.entries(values)) {
        const field = document.querySelector(`[name="${CSS.escape(name)}"]`);
        if (field && field.type !== "password" && field.type !== "file" && !Array.isArray(value)) {
            field.value = value;
        }
    }
}
