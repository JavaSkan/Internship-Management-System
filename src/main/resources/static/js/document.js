import { exampleData, pendingAction } from "./page.js";

const data = await exampleData();
for (const file of data.documents || []) {
    document.getElementById("empty").hidden = true;
    const row = document.createElement("li");
    row.append(file.fileName + " · " + file.type);
    if (file.currentCv) row.append(" · Current CV");
    if (file.type === "CV" && !file.currentCv) row.append(" ", pendingAction("Set as current CV"));
    if (file.canDelete) row.append(" ", pendingAction("Delete"));
    document.getElementById("documents").append(row);
}
