const main = document.getElementById("main-content");

export function feedback(message) {
    const output = document.getElementById("feedback");
    output.textContent = message;
    output.hidden = !message;
}

export function unavailableAction(label, owner) {
    const button = document.createElement("button");
    button.type = "button";
    button.disabled = true;
    button.textContent = label + " · Not implemented (" + owner + ")";
    return button;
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
    link.href = url.pathname + url.search;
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

export function fillForm(values = {}) {
    for (const [name, value] of Object.entries(values)) {
        const field = document.querySelector(`[name="${CSS.escape(name)}"]`);
        if (field && field.type !== "password" && field.type !== "file" && !Array.isArray(value)) {
            field.value = value;
        }
    }
}
