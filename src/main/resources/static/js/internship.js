import { detailsLink, exampleData, setText } from "./page.js";

const data = await exampleData();
for (const internship of data.internships || []) {
    document.getElementById("empty").hidden = true;
    const row = document.createElement("li");
    row.append(detailsLink("/internships/details.html", internship.id, internship.offerTitle),
        " · " + internship.companyName + " · " + internship.startDate + " – " + internship.endDate + " · " + internship.status);
    document.getElementById("internships").append(row);
}
if (data.internship) {
    for (const key of ["offerTitle", "companyName", "studentName", "startDate", "endDate", "status"]) {
        setText(key, data.internship[key]);
    }
    if (data.internship.applicationId) {
        const link = document.getElementById("application-link");
        link.hidden = false;
        link.href = detailsLink("/applications/details.html", data.internship.applicationId, "").href;
    }
}
