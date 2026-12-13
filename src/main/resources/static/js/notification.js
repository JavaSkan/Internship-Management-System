import { detailsLink, feedback, livePageData, recordItem, setText } from "./page.js?v=prototype-1";
import { requestJson } from "./api.js?v=prototype-1";
const list = document.getElementById("notifications");
const id = new URLSearchParams(location.search).get("id");
const data = await livePageData(async () => {
    if (list) return { notifications: await requestJson("/notifications/data") };
    if (!/^\d+$/.test(id ?? "")) return {};
    return { notification: await requestJson("/notifications/" + id + "/data") };
});
if (list) {
    const notifications = data.notifications || [];
    document.getElementById("empty").hidden = !data.notifications || notifications.length > 0;
    for (const notification of notifications) {
        const link = detailsLink("/notifications/details.html", notification.id, notification.title);
        list.append(recordItem(link, [notification.createdAt, !notification.read && "Unread"]));
    }
}
if (data.notification) {
    setText("notification-title", data.notification.title);
    setText("notification-message", data.notification.message);
    setText("notification-date", data.notification.createdAt);
    const actions = document.getElementById("notification-actions");
    if (data.notification.applicationId) {
        actions.append(detailsLink("/applications/details.html", data.notification.applicationId, "View application"));
    }
    if (data.notification.offerId) {
        actions.append(detailsLink("/offers/details.html", data.notification.offerId, "View offer"));
    }
    const remove = document.createElement("button");
        remove.type = "button";
        remove.textContent = "Delete notification";
        remove.addEventListener("click", async () => {
            try {
                await requestJson("/api/auth/csrf");
                await requestJson("/notifications/" + id + "/remove", { method: "POST" });
                location.assign("/notifications/list.html");
            } catch (error) {
                feedback(error.message);
            }
        });
    actions.append(remove);
}
