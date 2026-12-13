import { requestJson } from "./api.js?v=prototype-1";

export async function confirmAccountDeletion(accountId, message, onConfirmed) {
    const accountPath = "/api/accounts/" + encodeURIComponent(accountId);
    await requestJson(accountPath + "/deletion-eligibility", {}, { failure: "Could not check account deletion." });
    if (!window.confirm(message)) return null;

    onConfirmed?.();
    await requestJson("/api/auth/csrf");
    const result = await requestJson(accountPath + "/delete", { method: "POST", body: { confirmed: true } },
        { failure: "Could not delete the account." });
    const status = result?.status;
    if (status !== "DELETED" && status !== "PENDING") {
        throw new Error("Could not confirm the outcome of account deletion.");
    }
    return status;
}
