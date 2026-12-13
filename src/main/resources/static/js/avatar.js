const pictureUrl = "/api/profile/picture";

export function initials(name) {
    return name.trim().split(/\s+/).slice(0, 2).map(word => Array.from(word)[0]).join("").toUpperCase();
}

export function showAvatar(frame, name, onLoad) {
    const fallback = document.createElement("span");
    fallback.textContent = initials(name);
    const image = document.createElement("img");
    image.alt = "";
    image.hidden = true;
    image.addEventListener("load", () => { image.hidden = false; fallback.hidden = true; onLoad?.(); });
    frame.replaceChildren(fallback, image);
    image.src = pictureUrl;
}
