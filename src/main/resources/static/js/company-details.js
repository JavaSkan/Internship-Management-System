import { requestJson } from "./api.js?v=prototype-1";
import { initials } from "./avatar.js";
import { detailsLink, recordItem } from "./page.js?v=prototype-1";
import { offerDetailsPath } from "./offer-details.js";

export const companyDetailsPath = "/companies/details.html";

function companyUrl(id) {
    return `/companies/${encodeURIComponent(id)}`;
}

export function getCompany(id) {
    return requestJson(companyUrl(id));
}

export async function setFollowing(id, company, following) {
    await requestJson("/api/auth/csrf");
    const state = await requestJson(`${companyUrl(id)}/${following ? "follow" : "unfollow"}`, { method: "POST" });
    document.dispatchEvent(new CustomEvent("companyfollowchange", {
        detail: { id, name: company.name, industry: company.industry, following: state.following }
    }));
    return state.following;
}

export const companyDetailsView = {
    title: "Company profile",
    async render(container, id) { renderCompany(container, id, await getCompany(id)); }
};

export function renderCompany(container, id, company) {
    container.innerHTML = `
        <header class="panel company-heading">
            <div class="company-avatar" aria-hidden="true"></div>
            <div><h2></h2><p class="supporting-text"></p></div>
            <button type="button"></button>
        </header>
        <p class="notice" role="status" hidden></p>
        <section class="panel"><h3>About</h3><p class="record-copy"></p></section>
        <section class="panel"><h3>Contact</h3><dl></dl><p class="supporting-text">No contact information has been shared.</p></section>
        <section class="panel"><h3>Offers</h3><ul class="record-list dashboard-list"></ul><p class="supporting-text">There are no open offers from this company.</p><a class="offer-browse-link" href="/offers/list.html">Browse all offers</a></section>`;
    container.querySelector(".company-avatar").textContent = initials(company.name);
    container.querySelector("h2").textContent = company.name;
    container.querySelector(".company-heading p").textContent = company.industry ?? "";
    container.querySelector(".record-copy").textContent = company.description || "This company hasn’t added a description.";

    const contact = container.querySelector("dl");
    for (const [label, value] of [["Address", company.address], ["Email", company.email],
        ["Phone", company.phoneNumber], ["Website", company.website]]) {
        if (!value) continue;
        const term = document.createElement("dt");
        const entry = document.createElement("dd");
        term.textContent = label;
        entry.textContent = value;
        contact.append(term, entry);
    }
    const hasContact = contact.childElementCount > 0;
    contact.hidden = !hasContact;
    contact.nextElementSibling.hidden = hasContact;

    const list = container.querySelector("ul");
    for (const offer of company.offers ?? []) {
        list.append(recordItem(detailsLink(offerDetailsPath, offer.id, offer.title), [offer.location]));
    }
    list.nextElementSibling.hidden = list.childElementCount > 0;
    container.querySelector(".offer-browse-link").hidden = list.childElementCount > 0;

    let following = company.following;
    const notice = container.querySelector("[role=status]");
    const button = container.querySelector("button");
    function updateButton() {
        button.textContent = following ? "Unfollow" : "Follow company";
        button.classList.toggle("btn-secondary", following);
    }
    button.addEventListener("click", async () => {
        button.disabled = true;
        notice.hidden = false;
        notice.classList.remove("notice-error", "feedback-success");
        notice.textContent = following ? "Unfollowing company…" : "Following company…";
        try {
            following = await setFollowing(id, company, !following);
            updateButton();
            notice.textContent = following ? "Company followed." : "Company unfollowed.";
            notice.classList.add("feedback-success");
        } catch (error) {
            notice.textContent = error.message;
            notice.classList.add("notice-error");
        } finally {
            button.disabled = false;
        }
    });
    updateButton();
}
