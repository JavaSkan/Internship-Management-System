import { detailsLink, exampleData, pendingAction, recordItem, setText } from "./page.js?v=preview-2";

const data = await exampleData();
const list = document.getElementById("notifications");
if (list) {
    const notifications = data.notifications || [];
    document.getElementById("empty").hidden = notifications.length > 0;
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
    if (!data.notification.read) actions.append(pendingAction("Mark as read"));
    actions.append(pendingAction("Delete notification"));
}
