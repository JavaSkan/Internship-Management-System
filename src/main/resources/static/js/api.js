let redirectingToSignIn = false;

export function signInPath() {
    const next = location.pathname + location.search + location.hash;
    return "/accounts/login.html?" + new URLSearchParams({ next });
}

export async function requestJson(url, { method = "GET", body } = {}, messages = {}) {
    const headers = { Accept: "application/json" };
    if (body && !(body instanceof FormData) && !(body instanceof URLSearchParams)) {
        headers["Content-Type"] = "application/json";
        body = JSON.stringify(body);
    }
    if (method === "POST") {
        const csrf = document.cookie.split("; ").find(cookie => cookie.startsWith("XSRF-TOKEN="));
        if (csrf) headers["X-XSRF-TOKEN"] = decodeURIComponent(csrf.slice("XSRF-TOKEN=".length));
    }
    const response = await fetch(url, { method, body, headers });
    if (response.status === 204) return null;
    if (response.status === 401 && document.body.dataset.layout === "workspace" && !redirectingToSignIn) {
        redirectingToSignIn = true;
        location.replace(signInPath());
    }
    const payload = await response.json().catch(() => null);
    if (!response.ok || !payload) {
        const fallback = response.status === 401 ? messages.signIn || "Sign in to continue."
            : response.status === 403 ? "You do not have access to this action."
            : response.status === 413 ? "The upload exceeds the server size limit."
            : messages.failure || "The request could not be completed.";
        const error = new Error(payload?.detail || fallback);
        error.status = response.status;
        throw error;
    }
    return payload;
}
