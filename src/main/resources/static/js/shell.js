import { requestJson, signInPath } from "./api.js?v=prototype-1";

const roles = {
    STUDENT: "Student",
    COMPANY_RECRUITER: "Company recruiter",
    COMPANY_ADMIN: "Company administrator",
    UNIVERSITY_ADMIN: "University administrator"
};

const dashboard = { label: "Dashboard", path: "/accounts/dashboard.html", section: "dashboard", icon: "grid" };
const offers = { label: "Offers", path: "/offers/list.html", section: "offers", icon: "briefcase" };
const applications = { label: "Applications", path: "/applications/list.html", section: "applications", icon: "send" };
const myApplications = { ...applications, label: "My applications", mobileLabel: "Applications" };
const documents = { label: "Documents", path: "/documents/list.html", section: "documents", icon: "file-earmark-text" };
const internships = { label: "Internships", path: "/internships/list.html", section: "internships", icon: "calendar-week" };
const organization = { label: "Organization", path: "/organizations/details.html", section: "organizations", icon: "building" };
const members = { label: "Members", path: "/organizations/member-verification.html", section: "members", icon: "people" };
const approvals = { ...applications, label: "Approvals", path: "/applications/list.html?stage=university", icon: "clipboard-check" };
const createOrganization = { ...organization, path: "/organizations/form.html" };
const roleNavigation = {
    STUDENT: [offers, myApplications, documents, internships],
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

function icon(name) {
    const glyph = document.createElement("i");
    glyph.className = `bi bi-${name}`;
    glyph.setAttribute("aria-hidden", "true");
    return glyph;
}

function navLink({ path, label, mobileLabel, section, icon: glyph }) {
    const link = makeLink(path, "");
    link.title = label;
    link.setAttribute("aria-label", label);
    const text = document.createElement("span");
    text.className = "nav-label";
    text.textContent = label;
    link.append(icon(glyph), text);
    if (mobileLabel) {
        const compact = document.createElement("span");
        compact.className = "nav-mobile-label";
        compact.textContent = mobileLabel;
        link.dataset.mobileLabel = "";
        link.append(compact);
    }
    if (section === currentSection()) {
        if (new URL(link.href).pathname === location.pathname) link.setAttribute("aria-current", "page");
        else link.dataset.active = "";
    }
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
        const label = dark ? "Light theme" : "Dark theme";
        button.title = label;
        button.setAttribute("aria-label", label);
        button.replaceChildren(icon(dark ? "sun" : "moon"));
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
    navigation.id = "workspace-navigation";
    navigation.setAttribute("aria-label", "Main navigation");
    header.after(navigation);
    navigation.hidden = true;
    loadSession().then(account => {
        if (!account) return;
        const links = navigationFor(account);
        const work = document.createElement("div");
        work.className = "nav-group";
        const title = document.createElement("p");
        title.className = "nav-group-title";
        title.textContent = account.userType === "STUDENT" ? "Internship search" : "Work";
        work.append(title, ...links.map(navLink));
        navigation.append(navLink(dashboard));
        if (links.length) navigation.append(work);

        const user = makeLink("/accounts/profile.html", "", "sidebar-user");
        user.setAttribute("aria-label", "Profile");
        user.title = account.displayName;
        const initials = document.createElement("span");
        initials.className = "sidebar-avatar";
        initials.setAttribute("aria-hidden", "true");
        initials.textContent = account.displayName.trim().split(/\s+/).slice(0, 2).map(name => Array.from(name)[0]).join("").toUpperCase();
        const identity = document.createElement("span");
        identity.className = "sidebar-identity";
        const name = document.createElement("strong");
        name.textContent = account.displayName;
        const role = document.createElement("small");
        role.textContent = roles[account.userType];
        identity.append(name, role);
        user.append(initials, identity);
        navigation.append(user);

        const collapse = document.createElement("button");
        collapse.type = "button";
        collapse.className = "sidebar-toggle btn-secondary";
        collapse.setAttribute("aria-controls", navigation.id);
        let collapsed = false;
        try { collapsed = localStorage.getItem("ims-sidebar") === "collapsed"; } catch { /* Storage is optional. */ }
        function updateSidebar() {
            collapse.title = collapsed ? "Expand sidebar" : "Collapse sidebar";
            collapse.setAttribute("aria-label", collapse.title);
            collapse.setAttribute("aria-expanded", String(!collapsed));
            collapse.replaceChildren(icon(collapsed ? "layout-sidebar-inset" : "layout-sidebar"));
            document.body.classList.toggle("sidebar-collapsed", collapsed);
        }
        collapse.addEventListener("click", () => {
            collapsed = !collapsed;
            updateSidebar();
            try { localStorage.setItem("ims-sidebar", collapsed ? "collapsed" : "expanded"); } catch { /* Storage is optional. */ }
        });
        updateSidebar();

        wordmark.href = dashboard.path;
        wordmark.setAttribute("aria-label", "IMS dashboard");
        const notifications = makeLink("/notifications/list.html", "", "shell-icon");
        notifications.setAttribute("aria-label", "Notifications");
        notifications.title = "Notifications";
        notifications.append(icon("bell"));
        const profile = makeLink("/accounts/profile.html", "", "shell-icon mobile-profile");
        profile.setAttribute("aria-label", "Profile");
        profile.title = "Profile";
        profile.append(icon("person-circle"));
        actions.replaceChildren(toggle, notifications, profile);
        const brand = document.createElement("div");
        brand.className = "shell-brand";
        wordmark.replaceWith(brand);
        brand.append(wordmark, collapse);
        document.body.classList.add("has-workspace-nav");
        navigation.hidden = false;
    });
}

setupShell();
