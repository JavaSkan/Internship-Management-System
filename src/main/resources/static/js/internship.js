import { detailsLink, exampleData, recordItem, setText, statusLabel } from "./page.js?v=preview-2";

const data = await exampleData();
for (const internship of data.internships || []) {
    document.getElementById("empty").hidden = true;
    const dates = [internship.startDate, internship.endDate].filter(Boolean).join(" – ");
    const link = detailsLink("/internships/details.html", internship.id, internship.offerTitle);
    document.getElementById("internships").append(recordItem(link, [internship.companyName, dates, statusLabel(internship.status)]));
}
if (data.internship) {
    for (const key of ["offerTitle", "companyName", "studentName", "startDate", "endDate"]) {
        setText(key, data.internship[key]);
    }
    setText("status", statusLabel(data.internship.status));
    if (data.internship.applicationId) {
        const link = document.getElementById("application-link");
        link.hidden = false;
        link.href = detailsLink("/applications/details.html", data.internship.applicationId, "").href;
    }
}
