import { requestJson } from "./api.js?v=prototype-1";
import { feedback, livePageData, showPageVariant } from "./page.js?v=prototype-1";
import { renderStudentDashboard } from "./student-dashboard.js";
import { renderStaffDashboard } from "./staff-dashboard.js";

const { account } = await livePageData(async () => ({ account: await requestJson("/api/auth/me") }));
if (!account) {
    showPageVariant("dashboard-title");
    document.getElementById("dashboard-sign-in").hidden = false;
} else {
    const titles = {
        STUDENT: "Student dashboard",
        COMPANY_RECRUITER: "Recruiter dashboard",
        COMPANY_ADMIN: "Company administrator dashboard",
        UNIVERSITY_ADMIN: "University administrator dashboard"
    };
    showPageVariant("dashboard-title", titles[account.userType]);
    const status = document.getElementById("account-status");
    status.hidden = false;
    status.textContent = `Welcome, ${account.displayName}.`;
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

    document.getElementById("main-content").classList.add("dashboard-page");
    if (account.userType === "STUDENT") {
        await renderStudentDashboard(account);
    } else {
        await renderStaffDashboard(account);
    }
}
