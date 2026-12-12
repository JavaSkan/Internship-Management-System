export async function browserPreview(query) {
    const view = query.get("view");
    const state = query.get("state");
    const role = query.get("role");
    const stage = query.get("stage");
    if (state === "load-error") throw new Error("Preview data unavailable");
    if (!["populated", "empty", "error"].includes(state) && !(view === "accounts/register" && state === "mail-failed")) {
        throw new Error("Unknown preview state");
    }

    const response = await fetch("/mock/preview-fixtures.json?v=preview-2");
    if (!response.ok) throw new Error("Preview fixtures unavailable");
    const fixtures = await response.json();
    if (!Object.hasOwn(fixtures, view)) throw new Error("Unknown preview page");
    const model = fixtures[view];
    const data = { previewState: state, canCreateOrganization: true,
        canPublish: role === "COMPANY_RECRUITER", ...model.always };
    if (state === "empty") return data;

    Object.assign(data, model.populated, model.roles?.[role], model.stages?.[stage]);
    if (state === "error") Object.assign(data, { errorMessage: "Check the sample data and try again." }, model.error);
    if (state === "mail-failed") Object.assign(data, model.mailFailed);

    if (view === "offers/list") {
        const keyword = (query.get("q") || "").trim().toLowerCase();
        const location = (query.get("location") || "").trim().toLowerCase();
        data.offers = data.offers.filter(offer =>
            (offer.title.toLowerCase().includes(keyword) || offer.companyName.toLowerCase().includes(keyword))
            && offer.location.toLowerCase().includes(location));
    }

    if (data.application && role !== "UNIVERSITY_ADMIN" && stage !== "university" && query.has("id")) {
        const selected = fixtures["applications/list"].populated.applications
            .find(application => String(application.id) === query.get("id"));
        if (!selected) return { ...data, application: null };
        data.application = selected;
        if (view === "applications/details") {
            data.canWithdraw = role === "STUDENT" && ["PENDING", "ACCEPTED"].includes(selected.status);
            data.canConfirm = role === "STUDENT" && selected.status === "ACCEPTED";
            data.canReview = role === "COMPANY_RECRUITER" && selected.status === "PENDING";
        }
    }
    return data;
}
