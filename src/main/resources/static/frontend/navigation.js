document.querySelectorAll("form[data-next]").forEach((form) => {
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        window.location.href = form.dataset.next;
    });
});
