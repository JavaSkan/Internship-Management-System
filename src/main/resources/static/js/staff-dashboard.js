import { requestJson } from "./api.js?v=prototype-1";
import { detailsLink, recordItem, setText, statusChip, statusLabel } from "./page.js?v=prototype-1";

const applicationList = "/applications/list.html";
const memberList = "/organizations/member-verification.html";
const offerList = "/offers/list.html";

function nextStep(title, message, label, url) {
    setText("staff-next-title", title);
    setText("staff-next-description", message);
    const action = document.getElementById("staff-next-action");
    action.textContent = label;
    action.href = url;
    action.hidden = false;
}

export async function renderStaffDashboard(account) {
    document.getElementById("staff-dashboard").hidden = false;
    if (account.accessLevel === "ORGANIZATION_CREATION") {
        nextStep("Set up your organization", "Create its profile to start managing members and internship activity.",
            "Create organization", "/organizations/form.html");
        return;
    }
    if (account.accessLevel === "RESTRICTED") {
        nextStep("Your account access is restricted", "Check notifications for updates about your account.",
            "View notifications", "/notifications/list.html");
        return;
    }

    const recruiter = account.userType === "COMPANY_RECRUITER";
    const university = account.userType === "UNIVERSITY_ADMIN";
    let applications = [];
    let members = [];
    let offers = [];
    const sections = [];

    function chooseNextStep() {
        if (applications.length) {
            nextStep(university ? "Decide confirmed applications" : "Review new applications",
                university ? "Students are waiting for your university’s decision." : "Review the submitted documents and record a decision.",
                university ? "Review approvals" : "Review applications", applicationList);
        } else if (members.length) {
            nextStep("Review member requests", "Pending members are waiting for verification.", "Review requests", memberList);
        } else if (recruiter) {
            nextStep("Manage your internship offers", "Publish a new internship or review your current openings.", "Publish an offer", "/offers/form.html");
        } else if (university) {
            nextStep("Manage university reposts", "Share open offers with students from your university.", "Manage reposts", "/organizations/reposts.html");
        } else {
            nextStep("Manage company offers", "Review open offers and recruiter assignments.", "View company offers", offerList);
        }
    }

    if (recruiter || university) {
        const show = createSection(university ? "Awaiting university approval" : "Applications to review",
            applicationList, university ? "View approvals" : "View applications", "No applications are waiting for a decision.");
        function render() {
            show(applications.slice(0, 4).map(item => recordItem(
                detailsLink("/applications/details.html", item.id, item.offerTitle || "Internship application"),
                [item.studentName, university ? item.companyName : null], [statusChip(item.status)]
            )));
        }
        sections.push(load(show, "/api/applications", payload => {
            applications = payload.applications.filter(item => item.status === (university ? "STUDENT_CONFIRMED" : "PENDING"));
            render();
        }));
        document.addEventListener("applicationstatuschange", ({ detail }) => {
            applications = applications.filter(item => item.id !== detail.id);
            render();
            chooseNextStep();
        });
    }
    if (!recruiter) {
        const show = createSection("Member requests", memberList, "View members", "No member requests are waiting for review.");
        sections.push(load(show, "/organizations/member-requests", payload => {
            members = payload;
            show(members.slice(0, 4).map(member => recordItem(member.name, [member.email, statusLabel(member.accountType)])));
        }));
    }
    if (!university) {
        const show = createSection(recruiter ? "Assigned offers" : "Company offers", offerList, "View offers", "No offers to show.");
        function render() {
            show(offers.slice(0, 3).map(offer => recordItem(detailsLink("/offers/details.html", offer.id, offer.title),
                [offer.location], [statusChip(offer.status)])));
        }
        sections.push(load(show, "/api/offers?page=0", payload => { offers = payload.offers; render(); }));
        document.addEventListener("offerchange", ({ detail }) => {
            if (detail.removed) offers = offers.filter(item => item.id !== detail.id);
            else {
                const found = offers.find(item => item.id === detail.id);
                if (found) found.status = detail.status;
            }
            render();
        });
    }
    await Promise.all(sections);
    chooseNextStep();

    async function load(render, endpoint, onLoad) {
        try {
            onLoad(await requestJson(endpoint));
            chooseNextStep();
        } catch (error) {
            render([], error.message, () => load(render, endpoint, onLoad));
        }
    }
}

function createSection(title, url, linkLabel, emptyMessage) {
    const section = document.createElement("section");
    section.className = "panel";
    section.innerHTML = `<header class="dashboard-section-header"><h2></h2><a></a></header><div class="dashboard-results" role="status">Loading…</div>`;
    section.querySelector("h2").textContent = title;
    const link = section.querySelector("a");
    link.href = url;
    link.textContent = linkLabel;
    document.getElementById("staff-dashboard-grid").append(section);
    const output = section.querySelector(".dashboard-results");
    return (items, error, retry) => {
        output.replaceChildren();
        if (items.length) {
            const list = document.createElement("ul");
            list.className = "record-list dashboard-list";
            list.append(...items);
            output.append(list);
            return;
        }
        const message = document.createElement("p");
        message.className = error ? "notice notice-error" : "supporting-text";
        message.textContent = error || emptyMessage;
        output.append(message);
        if (retry) {
            const button = document.createElement("button");
            button.type = "button";
            button.className = "btn-secondary";
            button.textContent = "Retry";
            button.addEventListener("click", () => { button.disabled = true; retry(); });
            output.append(button);
        }
    };
}
