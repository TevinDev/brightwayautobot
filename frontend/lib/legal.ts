/**
 * Details used by the Terms of Service and Privacy Policy pages.
 * Fill in the bracketed company details and have an attorney review both pages, then set LEGAL_DRAFT to false.
 * Change LEGAL_VERSION here AND LegalVersions.CURRENT in the backend whenever the text changes in a way
 * customers must agree to again.
 */
export const LEGAL_DRAFT = true;
export const LEGAL_VERSION = "2026-12-05";
export const LEGAL_UPDATED = "5 December 2026";
export const COMPANY = {
  name: "Brightway Digital",
  registeredName: "[Registered company name]",
  registration: "[Company registration number]",
  address: "[Physical address, South Africa]",
  email: process.env.NEXT_PUBLIC_SUPPORT_EMAIL || "[support email address]",
  informationOfficer: "[Information Officer name]",
};
