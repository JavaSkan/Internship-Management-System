import { exampleData, fillForm } from "./page.js";

const data = await exampleData();
fillForm(data.formValues);
