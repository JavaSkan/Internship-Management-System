import { requestJson } from "./api.js?v=prototype-1";
import { feedback, livePageData, setText } from "./page.js?v=prototype-1";

const offers = ["Offers", "/offers/list.html", "/api/offers", data => data.length];
const applications = ["Applications", "/applications/list.html", "/api/applications", data => data.applications.length];
const accepted = ["Awaiting your confirmation", "/applications/list.html?acceptedOnly=true", "/api/applications?acceptedOnly=true",
    data => data.applications.length];
const internships = ["Internships", "/internships/list.html", "/api/internships", data => data.internships.length];
const organization = ["Organization", "/organizations/details.html", "/organizations/data", data => data.organization.name];
const members = ["Pending member requests", "/organizations/member-verification.html", "/organizations/member-requests", data => data.length];
const notifications = ["Unread notifications", "/notifications/list.html", "/notifications/data", data => data.filter(item => !item.read).length];

const { account } = await livePageData(async () => ({ account: await requestJson("/api/auth/me") }));
if (!account) {
    document.getElementById("dashboard-sign-in").hidden = false;
} else {
    const titles = {
        STUDENT: "Student dashboard",
        COMPANY_RECRUITER: "Recruiter dashboard",
        COMPANY_ADMIN: "Company administrator dashboard",
        UNIVERSITY_ADMIN: "University administrator dashboard"
    };
    setText("dashboard-title", titles[account.userType]);
    const status = document.getElementById("account-status");
    status.hidden = false;
    status.textContent = account.displayName;
    const signOut = document.getElementById("dashboard-sign-out");
    signOut.hidden = false;
    signOut.addEventListener("click", async () => {
        signOut.disabled = true;
        try {
            await requestJson("/api/auth/csrf");
            await requestJson("/api/auth/logout", { method: "POST" });
            location.assign("/accounts/login.html");
        } catch (error) {
            feedback(error.message);
            signOut.disabled = false;
        }
    });

    const rows = [];
    if (account.accessLevel === "ORGANIZATION_CREATION") {
        rows.push(["Create organization", "/organizations/form.html"]);
    } else if (account.accessLevel === "RESTRICTED") {
        status.textContent += " · Account access is restricted.";
        if (account.userType === "STUDENT" && account.accountStatus === "PENDING") rows.push(offers);
    } else {
        rows.push(...({
            STUDENT: [offers, accepted, applications, ["Saved documents", "/documents/list.html", "/documents", data => data.length], internships],
            COMPANY_RECRUITER: [["Publish an offer", "/offers/form.html"], ["Assigned offers", ...offers.slice(1)], applications, internships],
            COMPANY_ADMIN: [organization, members, ["Company offers", ...offers.slice(1)]],
            UNIVERSITY_ADMIN: [organization, members,
                ["Applications awaiting approval", "/applications/list.html?stage=university", ...applications.slice(2)],
                internships, ["University reposts", "/organizations/reposts.html"]]
        })[account.userType]);
    }
    rows.push(notifications);
    const list = document.getElementById("dashboard-data");
    await Promise.all(rows.map(async ([label, href, endpoint, summarize]) => {
        const link = document.createElement("a");
        link.href = href;
        link.textContent = label;
        list.append(link);
        if (endpoint) {
            const value = document.createElement("span");
            value.textContent = "Loading…";
            link.append(value);
            try {
                value.textContent = summarize(await requestJson(endpoint));
            } catch (error) {
                value.textContent = error.message;
            }
        }
    }));
}
