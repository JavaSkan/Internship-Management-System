// Normal pages start empty while their business APIs are under development.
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
    const state = new URLSearchParams(location.search).get("state");
    if (state) url.searchParams.set("state", state);
    const link = document.createElement("a");
    link.href = url.href;
    link.textContent = text;
    return link;
}

// Only the separately launched test frontend serves sample JSON.
export async function exampleData() {
    const query = new URLSearchParams(location.search);
    if (!query.has("state")) return {};
    query.set("view", location.pathname.slice(1).replace(/\.html$/, ""));
    try {
        const response = await fetch("/api/preview?" + query, { headers: { Accept: "application/json" } });
        if (!response.ok) throw new Error("Example unavailable");
        const data = await response.json();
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
        feedback("Sample data is available in the test frontend.");
        return {};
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
