import { requestJson } from "./api.js?v=prototype-1";
import { feedback, livePageData, setText } from "./page.js?v=prototype-1";

const id = new URLSearchParams(location.search).get("id");
const endpoint = "/companies/" + encodeURIComponent(id ?? "");
const button = document.getElementById("follow");
const { company } = await livePageData(async () => {
    if (!/^\d+$/.test(id ?? "")) return {};
    return { company: await requestJson(endpoint) };
});

if (company) {
    setText("company-name", company.name);
    for (const field of ["industry", "description"]) {
        if (!company[field]) continue;
        setText(field, company[field]);
        document.getElementById(field).hidden = false;
    }
    let following = company.following;
    function updateButton() {
        button.textContent = following ? "Following" : "Follow";
        button.setAttribute("aria-pressed", String(following));
    }
    button.addEventListener("click", async () => {
        button.disabled = true;
        feedback("");
        try {
            await requestJson("/api/auth/csrf");
            const state = await requestJson(endpoint + (following ? "/unfollow" : "/follow"), { method: "POST" });
            following = state.following;
            updateButton();
            feedback(following ? "Company followed." : "Company unfollowed.");
        } catch (error) {
            feedback(error.message);
        } finally {
            button.disabled = false;
        }
    });
    updateButton();
    button.disabled = false;
}
