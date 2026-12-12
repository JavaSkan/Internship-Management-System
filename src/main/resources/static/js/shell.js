import { requestJson, signInPath } from "./api.js?v=prototype-1";

const roles = {
    STUDENT: "Student",
    COMPANY_RECRUITER: "Company recruiter",
    COMPANY_ADMIN: "Company administrator",
    UNIVERSITY_ADMIN: "University administrator"
};

const dashboard = { label: "Dashboard", path: "/accounts/dashboard.html", section: "dashboard" };
const offers = { label: "Offers", path: "/offers/list.html", section: "offers" };
const applications = { label: "Applications", path: "/applications/list.html", section: "applications" };
const documents = { label: "Documents", path: "/documents/list.html", section: "documents" };
const internships = { label: "Internships", path: "/internships/list.html", section: "internships" };
const organization = { label: "Organization", path: "/organizations/details.html", section: "organizations" };
const members = { label: "Members", path: "/organizations/member-verification.html", section: "members" };
const approvals = { label: "Approvals", path: "/applications/list.html?stage=university", section: "applications" };
const createOrganization = { ...organization, path: "/organizations/form.html" };
const roleNavigation = {
    STUDENT: [offers, applications, documents, internships],
    COMPANY_RECRUITER: [offers, applications, internships],
    COMPANY_ADMIN: [organization, members, offers],
    UNIVERSITY_ADMIN: [approvals, internships, members, organization]
};

function makeLink(path, label, className) {
    const link = document.createElement("a");
    link.href = path;
    link.textContent = label;
    if (className) link.className = className;
    return link;
}

function themeToggle() {
    const root = document.documentElement;
    const device = matchMedia("(prefers-color-scheme: dark)");
    const button = document.createElement("button");
    button.className = "theme-toggle";
    button.type = "button";
    try {
        const saved = localStorage.getItem("ims-theme");
        if (saved === "light" || saved === "dark") root.dataset.theme = saved;
    } catch {
        // The device preference is available when storage is disabled.
    }
    function update() {
        const dark = root.dataset.theme ? root.dataset.theme === "dark" : device.matches;
        button.textContent = dark ? "Light theme" : "Dark theme";
        return dark;
    }
    button.addEventListener("click", () => {
        root.dataset.theme = update() ? "light" : "dark";
        try {
            localStorage.setItem("ims-theme", root.dataset.theme);
        } catch {
            // Apply the current theme even if it cannot be remembered.
        }
        update();
    });
    device.addEventListener("change", update);
    update();
    return button;
}

function navigationFor(account) {
    if (!account) return [offers];
    if (account.accessLevel === "ORGANIZATION_CREATION") return [createOrganization];
    if (account.accessLevel === "RESTRICTED") {
        return account.userType === "STUDENT" && account.accountStatus === "PENDING" ? [offers] : [];
    }
    if (account.accessLevel !== "FULL_ROLE_ACCESS" && account.accessLevel !== "ADMINISTRATION") return [];
    return roleNavigation[account.userType] || [];
}

async function loadSession() {
    try {
        const account = await requestJson("/api/auth/me");
        if (Object.hasOwn(roles, account.userType)) return account;
    } catch {
        // Feature data has its own loading and error states.
    }
    return null;
}

function currentSection() {
    if (location.pathname === dashboard.path) return "dashboard";
    if (location.pathname === "/organizations/member-verification.html") return "members";
    return location.pathname.split("/")[1];
}

function setupShell() {
    const header = document.getElementById("site-header");
    if (!header) {
        const legacyHeader = document.querySelector(".site-header .nav-inner");
        if (legacyHeader) legacyHeader.append(themeToggle());
        return;
    }
    const workspace = document.body.dataset.layout === "workspace";
    const row = document.createElement("div");
    row.className = "nav-inner shell-header";
    const actions = document.createElement("div");
    actions.className = "shell-actions";
    const toggle = themeToggle();
    const signIn = makeLink(workspace ? signInPath() : "/accounts/login.html", "Sign in");
    actions.append(toggle, signIn);
    const wordmark = makeLink("/index.html", "IMS", "wordmark");
    row.append(wordmark, actions);
    header.append(row);
    if (!workspace) {
        if (location.pathname === "/accounts/login.html") signIn.remove();
        const homeAction = document.getElementById("home-sign-in");
        if (homeAction) {
            loadSession().then(account => {
                if (!account) return;
                homeAction.href = signIn.href = dashboard.path;
                homeAction.textContent = "Open dashboard";
                signIn.textContent = dashboard.label;
            });
        }
        return;
    }

    const navigation = document.createElement("nav");
    navigation.className = "workspace-nav";
    navigation.setAttribute("aria-label", "Main navigation");
    header.after(navigation);
    function render(account, links) {
        navigation.replaceChildren(...links.map(({ path, label, section }) => {
            const link = makeLink(path, label);
            if (section === currentSection()) {
                if (new URL(link.href).pathname === location.pathname) link.setAttribute("aria-current", "page");
                else link.dataset.active = "";
            }
            return link;
        }));
        document.body.classList.toggle("has-workspace-nav", links.length > 0);
        navigation.hidden = !links.length;
        if (account) {
            wordmark.href = dashboard.path;
            wordmark.setAttribute("aria-label", "IMS dashboard");
            actions.replaceChildren(toggle,
                makeLink("/notifications/list.html", "Notifications"),
                makeLink("/accounts/profile.html", "Profile"));
        }
    }
    render(null, []);
    loadSession().then(account => render(account, account ? [dashboard, ...navigationFor(account)] : []));
}

setupShell();
