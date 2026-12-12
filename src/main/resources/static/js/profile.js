import { exampleData, fillForm } from "./page.js?v=preview-2";

const data = await exampleData();
if (data.profile) fillForm(data.profile);
