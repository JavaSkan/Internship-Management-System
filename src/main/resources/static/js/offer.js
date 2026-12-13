import { addOption, detailsLink, feedback, fillForm, livePageData, recordItem, showPageVariant, statusLabel } from "./page.js?v=prototype-1";
import { requestJson } from "./api.js?v=prototype-1";
import { applicationUrl, offerDetailsPath, renderOffer } from "./offer-details.js";
import { pulseSuccess } from "./motion.js";

const endpoint = "/api/offers";
const search = document.querySelector("form[role=search]");
const criteria = new URLSearchParams(location.search);
const requestedId = criteria.get("id");
const id = /^\d+$/.test(requestedId ?? "") ? requestedId : null;
const offerUrl = id && endpoint + "/" + id;
const details = document.getElementById("offer-details");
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
    document.getElementById("followed-companies-link").hidden = data.role !== "STUDENT";
    const mode = document.getElementById("mode");
    document.getElementById("work-mode-filter").hidden = data.role !== "STUDENT";
    mode.disabled = data.role !== "STUDENT";
    if (!mode.disabled) {
        addOption(mode, "INTERNSHIP", "Internship");
        addOption(mode, "PFE", "Final-year project");
    }
    fillForm({ q: criteria.get("q") || "", location: criteria.get("location") || "", mode: criteria.get("mode") || "" });
    const offers = data.offers || [];
    let heading;
    const empty = document.getElementById("empty");
    if (data.role === "COMPANY_RECRUITER") {
        heading = "Assigned offers";
        empty.textContent = "No assigned offers found.";
    }
    if (data.role === "COMPANY_ADMIN") {
        heading = "Company offers";
        empty.textContent = "No company offers found.";
    }
    const publish = document.getElementById("publish-offer");
    publish.hidden = !data.canPublish;
    publish.href = "/offers/form.html";
    showPageVariant("offers-heading", heading);
    empty.hidden = !data.offers || offers.length > 0;
    for (const offer of offers) {
        const title = offer.id == null ? offer.title : detailsLink(offerDetailsPath, offer.id, offer.title);
        const status = document.createElement("span");
        status.className = "status-chip";
        status.dataset.status = offer.status;
        status.textContent = statusLabel(offer.status);
        const actions = offer.canApply && offer.id != null ? [status, applyLink(offer)] : [status];
        const row = recordItem(title, [offer.companyName, offer.location], actions);
        row.dataset.offerId = offer.id;
        document.getElementById("offers").append(row);
    }
    document.addEventListener("offerchange", ({ detail }) => {
        const row = document.querySelector(`#offers [data-offer-id="${CSS.escape(String(detail.id))}"]`);
        if (!row) return;
        if (detail.removed) {
            row.remove();
            empty.hidden = document.getElementById("offers").childElementCount > 0;
            return;
        }
        const chip = row.querySelector(".status-chip");
        chip.dataset.status = detail.status;
        chip.textContent = statusLabel(detail.status);
    });
    if (data.role === "COMPANY_ADMIN") await setupReassignment();
}
if (details && data.offer) renderOffer(details, data.offer);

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
    showPageVariant("offer-form-title", requestedId !== null ? "Edit offer" : undefined);
    document.title = document.getElementById("offer-form-title").textContent + " | IMS";
    feedback(requestedId !== null ? "Loading offer…" : "Checking publishing access…");
    try {
        if (offerUrl) {
            const management = await requestJson(offerUrl + "/management");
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
        publication.hidden = fields.hidden = fields.disabled = button.disabled = false;
        feedback("");
    } catch (error) {
        feedback(error.message);
    }
    publication.addEventListener("submit", async event => {
        event.preventDefault();
        if (button.disabled) return;
        const body = Object.fromEntries(new FormData(publication));
        await perform(button, offerUrl ? "Saving offer…" : "Publishing offer…", async () => {
            const offer = await post(offerUrl ? offerUrl + "/edit" : endpoint, body);
            location.assign("/offers/details.html?id=" + encodeURIComponent(id ?? offer.id));
        });
    });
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
            const button = form.querySelector("button");
            perform(button, "Reassigning offers…", async () => {
                await post(endpoint + "/reassign", { offerIds: selected, targetRecruiterId: target.value });
                form.reset();
                feedback("Offers reassigned.");
                pulseSuccess(button);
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

async function perform(button, waiting, operation) {
    if (button.disabled) return;
    button.disabled = true;
    feedback(waiting);
    try {
        await operation();
    } catch (error) {
        feedback(error.message);
    } finally {
        button.disabled = false;
    }
}
