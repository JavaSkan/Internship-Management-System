import { requestJson } from "./api.js?v=prototype-1";
import { addOption, feedback, livePageData, recordItem, setText, statusLabel } from "./page.js?v=prototype-1";

const endpoint = "/universities/own/reposts";
const form = document.getElementById("repost-form");
const list = document.getElementById("reposts");
const select = form.elements.offerId;
let universityId;
let busy = false;

function render(page) {
    universityId = page.universityId;
    setText("university-name", page.universityName);
    select.replaceChildren(new Option("Choose an open offer", ""));
    for (const offer of page.availableOffers) {
        addOption(select, offer.id, [offer.title, offer.company].filter(Boolean).join(" · "));
    }
    form.hidden = page.availableOffers.length === 0;
    document.getElementById("no-available-offers").hidden = !form.hidden;
    document.getElementById("empty").hidden = page.reposts.length > 0;
    list.replaceChildren();
    for (const offer of page.reposts) {
        const remove = document.createElement("button");
        remove.type = "button";
        remove.textContent = "Remove repost";
        remove.setAttribute("aria-label", "Remove repost for " + offer.title);
        remove.addEventListener("click", () => update(remove, "/" + offer.id + "/remove", null, "Repost removed."));
        list.append(recordItem(offer.title, [offer.company, statusLabel(offer.status)], [remove]));
    }
    document.getElementById("repost-content").hidden = false;
}

async function update(button, suffix, body, success) {
    if (busy) return;
    busy = button.disabled = true;
    feedback(body ? "Reposting offer…" : "Removing repost…");
    try {
        await requestJson("/api/auth/csrf");
        await requestJson("/universities/" + universityId + "/reposts" + suffix, { method: "POST", body });
        try {
            render(await requestJson(endpoint));
            feedback(success);
        } catch {
            feedback(success + " Reload the page for the updated list.");
        }
    } catch (error) {
        feedback(error.message);
    } finally {
        busy = button.disabled = false;
    }
}

    const page = await livePageData(() => requestJson(endpoint));
    if (page.universityId) render(page);
    form.addEventListener("submit", event => {
        event.preventDefault();
        update(form.querySelector("button"), "", new FormData(form), "Offer reposted.");
    });
