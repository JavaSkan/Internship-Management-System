import { applicationDetailsPath, applicationDetailsView } from "./application-details.js";
import { companyDetailsPath, companyDetailsView } from "./company-details.js";
import { attachDetailsPanel } from "./details-panel.js";
import { documentDetailsPath, documentDetailsView } from "./document-details.js";
import { internshipDetailsPath, internshipDetailsView } from "./internship-details.js";
import { offerDetailsPath, offerDetailsView } from "./offer-details.js";

export function setupWorkspaceDetails() {
    attachDetailsPanel({
        [applicationDetailsPath]: applicationDetailsView,
        [companyDetailsPath]: companyDetailsView,
        [documentDetailsPath]: documentDetailsView,
        [internshipDetailsPath]: internshipDetailsView,
        [offerDetailsPath]: offerDetailsView
    });
}
