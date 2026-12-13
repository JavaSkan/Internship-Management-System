import { addOption, detailsLink, feedback, fillForm, livePageData, recordItem, setText, statusLabel } from "./page.js?v=prototype-1";
import { requestJson } from "./api.js?v=prototype-1";
import { applicationUrl, offerDetailsPath, offerDetailsView } from "./offer-details.js";
import { attachDetailsPanel } from "./details-panel.js";

const endpoint = "/api/offers";
const search = document.querySelector("form[role=search]");
const criteria = new URLSearchParams(location.search);
const requestedId = criteria.get("id");
const id = /^\d+$/.test(requestedId ?? "") ? requestedId : null;
const offerUrl = id && endpoint + "/" + id;
const details = document.getElementById("company-page");
const publication = document.getElementById("offer-publication");
const data = (!search && !details) ? {} : await livePageData(async () => {
    if (search) {
        const query = new URLSearchParams();
        for (const name of ["q", "location", "mode"]) {
            if (criteria.get(name)) query.set(name, criteria.get(name));
        }
        const [offers, account] = await Promise.all([requestJson(endpoint + "?" + query), requestJson("/api/auth/me")]);
        return { offers, role: account.userType,
            canPublish: account.userType === "COMPANY_RECRUITER" && account.accessLevel === "FULL_ROLE_ACCESS" };
    }
    return offerUrl ? { offer: await requestJson(offerUrl) } : {};
});
if (search) {
    search.hidden = data.role !== "STUDENT";
    const mode = document.getElementById("mode");
    document.getElementById("work-mode-filter").hidden = data.role !== "STUDENT";
    mode.disabled = data.role !== "STUDENT";
    if (!mode.disabled) {
        addOption(mode, "INTERNSHIP", "Internship");
        addOption(mode, "PFE", "Final-year project");
    }
    fillForm({ q: criteria.get("q") || "", location: criteria.get("location") || "", mode: criteria.get("mode") || "" });
    const offers = data.offers || [];
    const heading = document.getElementById("offers-heading");
    const empty = document.getElementById("empty");
    if (data.role === "COMPANY_RECRUITER") {
        heading.textContent = "Assigned offers";
        empty.textContent = "No assigned offers found.";
    }
    if (data.role === "COMPANY_ADMIN") {
        heading.textContent = "Company offers";
        empty.textContent = "No company offers found.";
        await setupReassignment();
    }
    const publish = document.getElementById("publish-offer");
    publish.hidden = !data.canPublish;
    publish.href = "/offers/form.html";
    document.getElementById("empty").hidden = offers.length > 0;
    if (data.role === "STUDENT") attachDetailsPanel({ [offerDetailsPath]: offerDetailsView });
    for (const offer of offers) {
        const title = offer.id == null ? offer.title : detailsLink(offerDetailsPath, offer.id, offer.title);
        const actions = offer.canApply && offer.id != null ? [applyLink(offer)] : [];
        document.getElementById("offers").append(recordItem(title, [
            offer.companyName, offer.location, statusLabel(offer.status)
        ], actions));
    }
}
if (data.offer) {
    for (const field of ["title", "companyName", "location", "description", "requirements", "startDate", "endDate"]) {
        setText(field, data.offer[field]);
    }
    setText("status", statusLabel(data.offer.status));
    setText("internshipType", data.offer.internshipType === "PFE" ? "Final-year project" : "Internship");
    const apply = document.getElementById("apply");
    apply.hidden = !data.offer.canApply;
    apply.href = applicationUrl(data.offer.id);
    if (data.offer.canFollow && data.offer.companyId != null) {
        details.href = "/companies/details.html?id=" + encodeURIComponent(data.offer.companyId);
        details.hidden = false;
    }
    if (data.offer.canManage) showOfferActions(data.offer);
}

function applyLink(offer) {
    const link = document.createElement("a");
    link.href = applicationUrl(offer.id);
    link.className = "btn";
    link.textContent = "Apply";
    link.setAttribute("aria-label", `Apply for ${offer.title}`);
    return link;
}

if (publication) {
    const button = publication.querySelector('button[type="submit"]');
    const fields = document.getElementById("publication-fields");
    try {
        if (offerUrl) {
            const management = await requestJson(offerUrl + "/management");
            setText("offer-form-title", "Edit offer");
            fillForm(management.offer);
            publication.elements.startDate.readOnly = management.datesLocked;
            publication.elements.endDate.readOnly = management.datesLocked;
            document.getElementById("dates-locked").hidden = !management.datesLocked;
            button.textContent = "Save offer";
        } else {
            if (requestedId !== null) throw new Error("This offer link is invalid.");
            const account = await requestJson("/api/auth/me");
            if (account.userType !== "COMPANY_RECRUITER" || account.accessLevel !== "FULL_ROLE_ACCESS") {
                throw new Error("Only an active company recruiter can publish an offer.");
            }
        }
        fields.hidden = fields.disabled = button.disabled = false;
    } catch (error) {
        feedback(error.message);
    }
    publication.addEventListener("submit", async event => {
        event.preventDefault();
        if (button.disabled) return;
        const body = Object.fromEntries(new FormData(publication));
        await perform(button, async () => {
            const offer = await post(offerUrl ? offerUrl + "/edit" : endpoint, body);
            location.assign("/offers/details.html?id=" + encodeURIComponent(id ?? offer.id));
        });
    });
}

function showOfferActions(offer) {
    const actions = document.getElementById("offer-actions");
    actions.hidden = false;
    actions.append(detailsLink("/offers/form.html", id, "Edit offer"));
    const action = offer.status === "OPEN" ? "close" : "reopen";
    addAction(action === "close" ? "Close offer" : "Reopen offer", async () => {
        await post(offerUrl + "/" + action);
        location.reload();
    });
    addAction("Remove offer", async () => {
        if (!window.confirm("Remove this offer? Offers with applications are archived.")) return;
        await post(offerUrl + "/delete", { confirmed: true });
        location.assign("/offers/list.html");
    });

    function addAction(label, operation) {
        const button = document.createElement("button");
        button.type = "button";
        button.textContent = label;
        button.addEventListener("click", () => perform(button, operation));
        actions.append(button);
    }
}

async function setupReassignment() {
    const form = document.getElementById("offer-reassignment");
    try {
        const [options, members] = await Promise.all([
            requestJson(endpoint + "/reassign"), requestJson("/organizations/members")
        ]);
        if (!options.offers.length || !options.recruiterIds.length) return;
        const choices = document.getElementById("reassignment-offers");
        for (const offer of options.offers) {
            const label = document.createElement("label");
            const checkbox = document.createElement("input");
            checkbox.type = "checkbox";
            checkbox.name = "offerIds";
            checkbox.value = offer.offerId;
            label.append(checkbox, " ", offer.title);
            choices.append(label, document.createElement("br"));
        }
        const target = form.elements.targetRecruiterId;
        addOption(target, "", "Choose a recruiter");
        const names = new Map(members.map(member => [member.id, member.name]));
        for (const recruiterId of options.recruiterIds) {
            addOption(target, recruiterId, names.get(recruiterId) ?? recruiterId);
        }
        form.hidden = false;
        form.addEventListener("submit", event => {
            event.preventDefault();
            const selected = new FormData(form).getAll("offerIds");
            if (!selected.length) {
                feedback("Select at least one offer.");
                return;
            }
            perform(form.querySelector("button"), async () => {
                await post(endpoint + "/reassign", { offerIds: selected, targetRecruiterId: target.value });
                form.reset();
                feedback("Offers reassigned.");
            });
        });
    } catch (error) {
        feedback(error.message);
    }
}

async function post(url, body) {
    await requestJson("/api/auth/csrf");
    return requestJson(url, { method: "POST", body });
}

async function perform(button, operation) {
    button.disabled = true;
    feedback("");
    try {
        await operation();
    } catch (error) {
        feedback(error.message);
    } finally {
        button.disabled = false;
    }
}
