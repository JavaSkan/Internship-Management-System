import { addEdgeResistance } from "./motion.js";

export function attachDetailsPanel(views) {
    const dialog = document.createElement("dialog");
    dialog.className = "details-panel";
    dialog.setAttribute("aria-labelledby", "details-panel-title");
    dialog.innerHTML = `
        <header class="details-panel-header">
            <h2 id="details-panel-title"></h2>
            <button class="btn-secondary" type="button" autofocus>Close</button>
        </header>
        <div class="details-panel-content"><div class="details-panel-body"></div></div>
        <footer class="details-panel-footer"><a class="btn btn-secondary" href="#">Open full page</a></footer>`;
    document.body.append(dialog);

    const heading = dialog.querySelector("h2");
    const close = dialog.querySelector("button");
    const content = dialog.querySelector(".details-panel-content");
    const body = content.querySelector(".details-panel-body");
    addEdgeResistance(content, body);
    const fullPage = dialog.querySelector(".details-panel-footer a");
    let opener;
    let closing = false;

    function update() {
        closing = false;
        const panel = history.state?.imsDetails;
        const view = panel && Object.hasOwn(views, panel.path) ? views[panel.path] : null;
        if (!view) {
            if (dialog.open) dialog.close();
            body.replaceChildren();
            if (opener?.isConnected) opener.focus({ preventScroll: true });
            else if (opener) {
                const title = document.querySelector("main h1");
                if (title) {
                    title.tabIndex = -1;
                    title.focus({ preventScroll: true });
                }
            }
            opener = null;
            return;
        }

        heading.textContent = view.title;
        const url = new URL(panel.path, location.origin);
        url.search = panel.query ?? "";
        url.searchParams.set("id", panel.id);
        fullPage.href = url.pathname + url.search;
        content.scrollTop = 0;
        if (!dialog.open) dialog.showModal();
        function load() {
            const status = document.createElement("p");
            status.setAttribute("role", "status");
            status.className = "notice";
            status.textContent = "Loading…";
            body.replaceChildren(status);
            // Each request renders into its own body so an older response cannot replace the selected record.
            const record = document.createElement("div");
            record.className = "details-panel-body";
            view.render(record, panel.id, new URLSearchParams(panel.query)).then(() => {
                if (status.parentNode === body) status.replaceWith(record);
            }).catch(error => {
                if (status.parentNode !== body) return;
                status.textContent = error.message;
                status.classList.add("notice-error");
                const retry = document.createElement("button");
                retry.type = "button";
                retry.textContent = "Retry";
                retry.addEventListener("click", load);
                body.replaceChildren(status, retry);
            });
        }
        load();
    }

    document.addEventListener("click", event => {
        if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
        const link = event.target.closest("a[href]");
        if (!link || link === fullPage || link.origin !== location.origin || link.target || link.hasAttribute("download")) return;
        if (!Object.hasOwn(views, link.pathname)) return;
        const url = new URL(link.href);
        const id = url.searchParams.get("id");
        if (!/^\d+$/.test(id ?? "")) return;

        event.preventDefault();
        const state = { ...history.state, imsDetails: { path: link.pathname, id, query: url.search } };
        if (dialog.open) history.replaceState(state, "");
        else {
            opener = link;
            history.pushState(state, "");
        }
        update();
    });

    function closePanel() {
        if (closing) return;
        closing = true;
        history.back();
    }

    close.addEventListener("click", closePanel);
    dialog.addEventListener("cancel", event => {
        event.preventDefault();
        closePanel();
    });
    window.addEventListener("popstate", update);
    update();
}
