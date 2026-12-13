import { requestJson } from "./api.js?v=prototype-1";
import { detailsLink, recordItem, setText, statusLabel } from "./page.js?v=prototype-1";
import { applicationDetailsPath, applicationDetailsView } from "./application-details.js";
import { offerDetailsPath, offerDetailsView } from "./offer-details.js";
import { attachDetailsPanel } from "./details-panel.js";

export async function renderStudentDashboard(account) {
    const dashboard = document.getElementById("student-dashboard");
    dashboard.hidden = false;
    document.getElementById("main-content").classList.add("student-dashboard-page");
    setText("account-status", `Welcome, ${account.displayName}.`);
    attachDetailsPanel({ [applicationDetailsPath]: applicationDetailsView, [offerDetailsPath]: offerDetailsView });

    const fullAccess = account.accessLevel === "FULL_ROLE_ACCESS";
    if (account.accountStatus === "PENDING") {
        nextStep("Waiting for university verification", "You can browse offers while your university reviews your account.",
            "Browse offers", "/offers/list.html");
    } else if (!fullAccess) {
        nextStep("Your account access is restricted", "Check your profile or notifications for your account status.",
            "Open profile", "/accounts/profile.html");
        return;
    }

    const offers = loadSection("student-offers", "/api/offers", payload => payload, rows => {
        renderList("student-offers", rows.slice(0, 3).map(offer => recordItem(
            detailsLink(offerDetailsPath, offer.id, offer.title), [offer.companyName, offer.location]
        )), "There are no open offers right now.");
    });
    if (!fullAccess) return offers;

    let applications;
    let documents;
    let internships;
    let initialLoad = true;
    function refreshNextStep() {
        if (!initialLoad) chooseNextStep(applications, documents, internships);
    }
    document.addEventListener("applicationstatuschange", ({ detail }) => {
        const updated = applications?.find(application => application.id === detail.id);
        if (!updated) return;
        updated.status = detail.status;
        const status = dashboard.querySelector(`[data-application-id="${CSS.escape(String(detail.id))}"]`);
        if (status) {
            status.dataset.status = detail.status;
            status.textContent = statusLabel(detail.status);
        }
        refreshNextStep();
    });
    await Promise.all([
        offers,
        loadSection("student-applications", "/api/applications", payload => payload.applications, rows => {
            applications = rows;
            renderApplications(rows);
            refreshNextStep();
        }),
        loadSection("student-documents", "/documents", payload => payload, rows => {
            documents = rows;
            renderList("student-documents", [["CV", "CV"], ["Cover letter", "COVER_LETTER"]].map(([label, type]) => {
                const saved = rows.filter(file => file.type === type);
                const file = saved.find(item => item.currentCv) ?? saved[0];
                return recordItem(label, [file?.fileName ?? "No file saved"]);
            }));
            refreshNextStep();
        }),
        loadSection("student-internships", "/api/internships", payload => payload.internships, rows => {
            internships = rows;
            renderList("student-internships", rows.slice(0, 2).map(internship => recordItem(
                detailsLink("/internships/details.html", internship.id, internship.offerTitle || "Internship"),
                [internship.companyName, statusLabel(internship.status)]
            )), "Approved internships will appear here.");
            refreshNextStep();
        })
    ]);
    initialLoad = false;
    refreshNextStep();
}

function nextStep(title, message, label, href) {
    setText("student-next-title", title);
    setText("student-next-description", message);
    const link = document.getElementById("student-next-action");
    link.textContent = label;
    link.href = href;
    link.hidden = false;
}

function chooseNextStep(applications, documents, internships) {
    const accepted = applications?.filter(application => application.status === "ACCEPTED") ?? [];
    if (accepted.length) {
        nextStep("Review your accepted applications", "Confirm an acceptance to send it to your university for approval.",
            "Review acceptances", "/applications/list.html?acceptedOnly=true");
        return;
    }
    const now = new Date();
    now.setHours(0, 0, 0, 0);
    const upcoming = internships?.find(item => item.status === "CONFIRMED" && new Date(`${item.endDate}T00:00:00`) >= now);
    if (upcoming) {
        nextStep("Review your internship details", upcoming.offerTitle || "Your internship has been approved.",
            "View internship", detailsLink("/internships/details.html", upcoming.id, "").href);
        return;
    }
    if (documents && (!documents.some(file => file.type === "CV") || !documents.some(file => file.type === "COVER_LETTER"))) {
        nextStep("Prepare your application documents", "Save a CV and cover letter so you can reuse them when you apply.",
            "Manage documents", "/documents/list.html");
        return;
    }
    nextStep("Find your next internship", "Explore open offers and apply when you find a match.", "Browse offers", "/offers/list.html");
}

async function loadSection(id, url, select, render) {
    const section = document.getElementById(id);
    section.hidden = false;
    const output = section.querySelector(".dashboard-results");
    const status = document.createElement("p");
    status.className = "supporting-text";
    status.setAttribute("role", "status");
    status.textContent = "Loading…";
    output.replaceChildren(status);
    section.setAttribute("aria-busy", "true");
    try {
        render(select(await requestJson(url)));
    } catch (error) {
        status.textContent = error.message;
        status.className = "notice notice-error";
        const retry = document.createElement("button");
        retry.className = "btn-secondary";
        retry.type = "button";
        retry.textContent = "Retry";
        retry.addEventListener("click", () => loadSection(id, url, select, render));
        output.replaceChildren(status, retry);
    } finally {
        section.removeAttribute("aria-busy");
    }
}

function renderApplications(applications) {
    const items = applications.slice(0, 4).map(application => {
        const link = detailsLink(applicationDetailsPath, application.id, application.offerTitle || "Internship application");
        const status = document.createElement("span");
        status.className = "status-chip";
        status.dataset.applicationId = application.id;
        status.dataset.status = application.status;
        status.textContent = statusLabel(application.status);
        return recordItem(link, [application.companyName], [status]);
    });
    renderList("student-applications", items, "You haven’t submitted any applications yet.");
}

function renderList(id, items, emptyMessage) {
    const output = document.querySelector(`#${id} .dashboard-results`);
    if (!items.length) {
        const empty = document.createElement("p");
        empty.className = "supporting-text";
        empty.textContent = emptyMessage;
        output.replaceChildren(empty);
        return;
    }
    const list = document.createElement("ul");
    list.className = "record-list dashboard-list";
    list.append(...items);
    output.replaceChildren(list);
}
