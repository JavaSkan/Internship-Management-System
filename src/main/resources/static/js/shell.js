const roles = {
    STUDENT: "Student",
    COMPANY_RECRUITER: "Company recruiter",
    COMPANY_ADMIN: "Company administrator",
    UNIVERSITY_ADMIN: "University administrator"
};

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

const query = new URLSearchParams(location.search);
const state = query.get("state");
export const isPreview = query.has("state");
const requestedRole = query.get("role");
export const previewRole = isPreview
    ? (Object.hasOwn(roles, requestedRole) ? requestedRole : query.get("stage") === "university" ? "UNIVERSITY_ADMIN" : "STUDENT")
    : null;

export function previewPath(path, role = previewRole) {
    if (!isPreview) return path;
    const url = new URL(path, location.origin);
    if (!url.searchParams.has("state")) url.searchParams.set("state", state);
    if (role) url.searchParams.set("role", role);
    return url.pathname + url.search + url.hash;
}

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

function addPreviewControls(main) {
    const panel = document.createElement("div");
    panel.className = "demo-banner";
    const note = document.createElement("strong");
    note.textContent = "Mock preview";
    const roleField = document.createElement("label");
    roleField.textContent = "Account type";
    const picker = document.createElement("select");
    for (const [role, label] of Object.entries(roles)) picker.add(new Option(label, role));
    picker.value = previewRole;
    picker.addEventListener("change", () => {
        location.assign(previewPath(roleNavigation[picker.value][0].path, picker.value));
    });
    roleField.append(picker);
    const fixtureField = document.createElement("label");
    fixtureField.textContent = "Page state";
    const fixtures = document.createElement("select");
    for (const [value, label] of [["populated", "With data"], ["empty", "Empty"], ["load-error", "Load error"], ["error", "Action error"]]) {
        fixtures.add(new Option(label, value));
    }
    fixtures.value = state;
    fixtures.addEventListener("change", () => {
        query.set("state", fixtures.value);
        query.set("role", previewRole);
        if (fixtures.value === "populated" && location.pathname === offers.path) {
            for (const filter of ["q", "location", "mode"]) query.delete(filter);
        }
        location.search = query.toString();
    });
    fixtureField.append(fixtures);
    panel.append(note, roleField, fixtureField);
    main.before(panel);
}

function navigationFor(account) {
    if (!account) return [offers];
    if (account.accessLevel === "ORGANIZATION_CREATION") return [createOrganization];
    if (account.accessLevel === "RESTRICTED") return account.userType === "STUDENT" ? [offers] : [];
    if (account.accessLevel !== "FULL_ROLE_ACCESS" && account.accessLevel !== "ADMINISTRATION") return [];
    return roleNavigation[account.userType] || [];
}

async function loadSession() {
    try {
        const response = await fetch("/api/auth/me", { headers: { Accept: "application/json" } });
        if (response.ok && response.headers.get("Content-Type")?.includes("application/json")) {
            const account = await response.json();
            if (Object.hasOwn(roles, account.userType)) return account;
        }
    } catch {
        // Feature data has its own loading and error states.
    }
    return null;
}

function currentSection() {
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
    const main = document.getElementById("main-content");
    const row = document.createElement("div");
    row.className = "nav-inner shell-header";
    const actions = document.createElement("div");
    actions.className = "shell-actions";
    const toggle = themeToggle();
    const signIn = makeLink("/accounts/login.html", "Sign in");
    actions.append(toggle, signIn);
    row.append(makeLink("/index.html", "IMS", "wordmark"), actions);
    header.append(row);
    if (document.body.dataset.layout !== "workspace") {
        if (location.pathname === "/accounts/login.html") signIn.remove();
        if (isPreview) {
            const note = document.createElement("p");
            note.className = "public-demo-note";
            note.textContent = "Mock preview. This page uses sample data.";
            main.prepend(note);
        }
        return;
    }

    const navigation = document.createElement("nav");
    navigation.className = "workspace-nav";
    navigation.setAttribute("aria-label", "Main navigation");
    header.after(navigation);
    if (isPreview) {
        addPreviewControls(main);
        for (const link of main.querySelectorAll('a[href^="/"]')) {
            if (!link.hidden) link.href = previewPath(link.getAttribute("href"));
        }
    }
    function render(account, links) {
        navigation.replaceChildren(...links.map(({ path, label, section }) => {
            const link = makeLink(previewPath(path), label);
            if (section === currentSection()) {
                if (new URL(link.href).pathname === location.pathname) link.setAttribute("aria-current", "page");
                else link.dataset.active = "";
            }
            return link;
        }));
        document.body.classList.toggle("has-workspace-nav", links.length > 0);
        navigation.hidden = !links.length;
        if (account) actions.replaceChildren(toggle,
            makeLink(previewPath("/notifications/list.html"), "Notifications"),
            makeLink(previewPath("/accounts/profile.html"), "Profile"));
    }
    if (previewRole) render({ userType: previewRole }, roleNavigation[previewRole]);
    else {
        render(null, navigationFor(null));
        loadSession().then(account => render(account, navigationFor(account)));
    }
}

setupShell();
