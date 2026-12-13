import { requestJson } from "./api.js?v=prototype-1";
import { detailsLink, feedback, livePageData, recordItem } from "./page.js?v=prototype-1";
import { companyDetailsPath, getCompany, renderCompany, setFollowing } from "./company-details.js";

const list = document.getElementById("followed-companies");
const details = document.getElementById("company-details");
const id = new URLSearchParams(location.search).get("id");

if (list) {
    const { companies } = await livePageData(async () => ({ companies: await requestJson("/companies/following") }));
    if (companies) {
        function updateEmpty() {
            document.getElementById("empty").hidden = list.childElementCount > 0;
        }

        function addCompany(company) {
            const link = detailsLink(companyDetailsPath, company.id, company.name);
            const unfollow = document.createElement("button");
            unfollow.type = "button";
            unfollow.className = "btn-secondary";
            unfollow.textContent = "Unfollow";
            unfollow.setAttribute("aria-label", `Unfollow ${company.name}`);
            unfollow.addEventListener("click", async () => {
                unfollow.disabled = true;
                feedback("Unfollowing company…");
                try {
                    await setFollowing(company.id, company, false);
                    feedback(`Unfollowed ${company.name}.`);
                    const next = list.querySelector("a") ?? document.querySelector("#empty a");
                    next?.focus({ preventScroll: true });
                } catch (error) {
                    feedback(error.message);
                } finally {
                    unfollow.disabled = false;
                }
            });
            const row = recordItem(link, [company.industry], [unfollow]);
            row.dataset.companyId = company.id;
            list.append(row);
        }

        for (const company of companies) addCompany(company);
        updateEmpty();
        document.addEventListener("companyfollowchange", ({ detail }) => {
            const row = list.querySelector(`[data-company-id="${CSS.escape(String(detail.id))}"]`);
            if (detail.following && !row) addCompany(detail);
            else if (!detail.following) row?.remove();
            updateEmpty();
        });
    }
} else if (details) {
    const { company } = await livePageData(async () => /^\d+$/.test(id ?? "") ? { company: await getCompany(id) } : {});
    if (company) renderCompany(details, id, company);
}
