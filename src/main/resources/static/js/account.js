import { exampleData, fillForm, setText } from "./page.js?v=preview-2";

const data = await exampleData();
if (data.verificationMessage) {
    setText("verification-message", data.verificationMessage);
    const verified = data.verificationStatus === "verified";
    setText("verification-title", verified ? "Email verified" : "Verification link unavailable");
    document.querySelector("form").hidden = verified;
}
fillForm(data.formValues);
