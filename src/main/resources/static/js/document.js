import { exampleData, pendingAction, recordItem } from "./page.js?v=preview-2";

const data = await exampleData();
for (const file of data.documents || []) {
    document.getElementById("empty").hidden = true;
    const actions = [];
    if (file.type === "CV" && !file.currentCv) actions.push(pendingAction("Set as current CV"));
    if (file.canDelete) actions.push(pendingAction("Delete"));
    document.getElementById("documents").append(recordItem(file.fileName, [file.currentCv ? "Current CV" : file.type], actions));
}
