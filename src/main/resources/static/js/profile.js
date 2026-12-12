import { exampleData, fillForm } from "./page.js";

const data = await exampleData();
if (data.profile) fillForm(data.profile);
