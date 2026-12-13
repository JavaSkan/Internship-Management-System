import { requestJson } from "./api.js?v=prototype-1";

export async function deleteAccount(accountId, confirmMessage, onReady) {
    const endpoint = `/api/accounts/${encodeURIComponent(accountId)}`;
    await requestJson(`${endpoint}/deletion-eligibility`);
    if (!window.confirm(confirmMessage)) return null;
    onReady();
    await requestJson("/api/auth/csrf");
    return requestJson(`${endpoint}/delete`, { method: "POST", body: { confirmed: true } });
}
