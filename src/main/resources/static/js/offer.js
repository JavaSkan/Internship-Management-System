import { addOption, detailsLink, feedback, fillForm, livePageData, recordItem, showPageVariant, statusChip } from "./page.js?v=prototype-1";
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
if (search) await setupOfferList();
if (details) {
    const { offer } = await livePageData(async () => offerUrl ? { offer: await requestJson(offerUrl) } : {});
    if (offer) renderOffer(details, offer);
}

async function setupOfferList() {
    const list = document.getElementById("offers");
    const skeletons = document.getElementById("offer-skeletons");
    const empty = document.getElementById("empty");
    const pagination = document.getElementById("offer-pagination");
    const previous = document.getElementById("previous-offers");
    const next = document.getElementById("next-offers");
    const pageNumber = document.getElementById("offer-page-number");
    const filterNames = ["q", "location", "mode"];
    let filters = readFilters(criteria);
    let page = readPage(criteria);
    let requestId = 0;
    const { result, account } = await livePageData(async () => {
        const [result, account] = await Promise.all([getPage(filters, page), requestJson("/api/auth/me")]);
        return { result, account };
    });
    setLoading(false);
    if (!result) return;

    const student = account.userType === "STUDENT";
    search.hidden = !student;
    document.getElementById("followed-companies-link").hidden = !student;
    const mode = document.getElementById("mode");
    document.getElementById("work-mode-filter").hidden = !student;
    mode.disabled = !student;
    if (student) {
        addOption(mode, "INTERNSHIP", "Internship");
        addOption(mode, "PFE", "Final-year project");
    }
    let heading;
    if (account.userType === "COMPANY_RECRUITER") {
        heading = "Assigned offers";
        empty.textContent = "No assigned offers found.";
    }
    if (account.userType === "COMPANY_ADMIN") {
        heading = "Company offers";
        empty.textContent = "No company offers found.";
    }
    document.getElementById("publish-offer").hidden =
        account.userType !== "COMPANY_RECRUITER" || account.accessLevel !== "FULL_ROLE_ACCESS";
    showPageVariant("offers-heading", heading);

    let current = result;
    fillSearch();
    render();
    search.addEventListener("submit", event => {
        event.preventDefault();
        load(readFilters(new FormData(search)), 0);
    });
    document.getElementById("clear-offer-filters").addEventListener("click", event => {
        if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
        event.preventDefault();
        load(new URLSearchParams(), 0);
    });
    previous.addEventListener("click", () => {
        if (skeletons.hidden && page > 0) load(filters, page - 1);
    });
    next.addEventListener("click", () => {
        if (skeletons.hidden && current.hasNext) load(filters, page + 1);
    });
    window.addEventListener("popstate", () => {
        const params = new URLSearchParams(location.search);
        load(readFilters(params), readPage(params), false);
    });
    document.addEventListener("offerchange", ({ detail }) => {
        const index = current.offers.findIndex(offer => String(offer.id) === String(detail.id));
        if (index < 0) return;
        if (detail.removed) {
            const destination = current.offers.length === 1 && !current.hasNext ? Math.max(0, page - 1) : page;
            load(filters, destination);
            return;
        }
        current.offers[index].status = detail.status;
        list.children[index].querySelector(".status-chip").replaceWith(statusChip(detail.status));
    });
    if (account.userType === "COMPANY_ADMIN") {
        const panel = document.getElementById("reassignment-panel");
        panel.hidden = false;
        async function loadOptions() {
            if (!panel.open || panel.getAttribute("aria-busy") === "true") return;
            panel.setAttribute("aria-busy", "true");
            if (await setupReassignment()) panel.removeEventListener("toggle", loadOptions);
            panel.removeAttribute("aria-busy");
        }
        panel.addEventListener("toggle", loadOptions);
    }

    function readFilters(values) {
        const query = new URLSearchParams();
        for (const name of filterNames) {
            const value = values.get(name)?.trim();
            if (value) query.set(name, value);
        }
        return query;
    }

    function readPage(values) {
        const number = Number(values.get("page"));
        return Number.isSafeInteger(number) && number > 0 ? number - 1 : 0;
    }

    function getPage(query, index) {
        const params = new URLSearchParams(query);
        params.set("page", index);
        return requestJson(endpoint + "?" + params);
    }

    function setLoading(loading) {
        skeletons.hidden = !loading;
        list.hidden = loading;
        list.setAttribute("aria-busy", String(loading));
        if (loading) empty.hidden = true;
    }

    function render() {
        list.replaceChildren(...current.offers.map(offer => {
            const title = detailsLink(offerDetailsPath, offer.id, offer.title);
            const actions = [statusChip(offer.status)];
            if (offer.canApply) actions.push(applyLink(offer));
            return recordItem(title, [offer.companyName, offer.location], actions);
        }));
        empty.hidden = current.offers.length > 0;
        pagination.hidden = page === 0 && !current.hasNext;
        pageNumber.textContent = "Page " + (page + 1);
        previous.disabled = page === 0;
        next.disabled = !current.hasNext;
    }

    function fillSearch() {
        fillForm(Object.fromEntries(filterNames.map(name => [name, filters.get(name) || ""])));
    }

    async function load(query, index, updateHistory = true) {
        const id = ++requestId;
        setLoading(true);
        feedback("Loading offers…");
        try {
            const response = await getPage(query, index);
            if (id !== requestId) return;
            if (updateHistory) {
                const url = new URL(location.href);
                const params = new URLSearchParams(query);
                if (index > 0) params.set("page", index + 1);
                url.search = params;
                if (url.href !== location.href) history.pushState(null, "", url);
            }
            current = response;
            filters = query;
            page = index;
            fillSearch();
            render();
            feedback("");
        } catch (error) {
            if (id !== requestId) return;
            empty.hidden = current.offers.length > 0;
            feedback(error.message);
        } finally {
            if (id === requestId) setLoading(false);
        }
    }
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
    const status = document.getElementById("reassignment-status");
    status.textContent = "Loading reassignment options…";
    status.hidden = false;
    try {
        const [options, members] = await Promise.all([
            requestJson(endpoint + "/reassign"), requestJson("/organizations/members")
        ]);
        if (!options.offers.length || !options.recruiterIds.length) {
            status.textContent = "There are no offers or eligible recruiters for reassignment.";
            return true;
        }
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
        status.hidden = true;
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
        return true;
    } catch (error) {
        status.textContent = error.message;
        return false;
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
