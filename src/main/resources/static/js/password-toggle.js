for (const input of document.querySelectorAll('input[type="password"][data-password-toggle]')) {
    const control = document.createElement("div");
    control.className = "password-control";

    const button = document.createElement("button");
    button.type = "button";
    button.className = "password-toggle";
    button.setAttribute("aria-controls", input.id);

    const icon = document.createElement("i");
    icon.setAttribute("aria-hidden", "true");
    button.append(icon);

    const label = input.dataset.passwordToggle || "password";
    function setVisible(visible) {
        input.type = visible ? "text" : "password";
        const action = `${visible ? "Hide" : "Show"} ${label}`;
        button.setAttribute("aria-label", action);
        button.title = action;
        icon.className = visible ? "bi bi-eye-slash" : "bi bi-eye";
    }

    input.spellcheck = false;
    input.autocapitalize = "off";
    setVisible(false);
    button.addEventListener("click", () => setVisible(input.type === "password"));
    input.form.addEventListener("submit", () => setVisible(false), { capture: true });
    input.form.addEventListener("reset", () => setVisible(false));
    input.before(control);
    control.append(input, button);
}
