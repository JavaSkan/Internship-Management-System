const button = document.getElementById("test-message");
const output = document.getElementById("message");

button.addEventListener("click", async () => {
    button.disabled = true;
    output.textContent = "Contacting Spring Boot…";
    try {
        const response = await fetch("/api/message", {
            headers: { Accept: "application/json" },
            cache: "no-store"
        });
        if (!response.ok) throw new Error("Request failed");
        const data = await response.json();
        if (typeof data.message !== "string") throw new Error("Invalid response");
        output.textContent = data.message;
    } catch {
        output.textContent = "Could not read the backend response. Check that Spring Boot is running and try again.";
    } finally {
        button.disabled = false;
    }
});
