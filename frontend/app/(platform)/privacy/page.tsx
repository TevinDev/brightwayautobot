import type { Metadata } from "next";
import Link from "next/link";
import LegalPage from "@/components/legal/LegalPage";
import { COMPANY } from "@/lib/legal";
export const metadata: Metadata = { title: "Privacy policy | Brightway Digital" };
export default function PrivacyPage() {
  return (
    <LegalPage title="Privacy policy">
      <p>
        This policy explains how {COMPANY.registeredName}, trading as {COMPANY.name}, looks after personal information under
        the Protection of Personal Information Act (POPIA). We are the &quot;responsible party&quot; for the information of
        our customers. Our Information Officer is {COMPANY.informationOfficer} ({COMPANY.email}).
      </p>

      <h2>1. What we collect and why</h2>
      <ul>
        <li><strong>Your account:</strong> name, email, cellphone number and a password (stored only as a one-way hash). Used to create and secure your account and to contact you about it.</li>
        <li><strong>Your business:</strong> business name, category, contact details, opening hours and the content you add to your website. Used to build and publish your website.</li>
        <li><strong>Payments:</strong> plan and payment records (amount, date, status). Card details go straight to PayFast and are never stored by us.</li>
        <li><strong>Shop owners:</strong> bank name and the last 4 digits of your account, and your PayFast merchant details. Sensitive values are encrypted.</li>
        <li><strong>Your customers (shop orders and enquiries):</strong> name, phone number, delivery address and message that a visitor sends through your website. We keep this on your behalf so you can serve them.</li>
        <li><strong>Website visits:</strong> a count of page views per day and page. No names, no IP addresses stored, no tracking cookies and no third-party trackers.</li>
        <li><strong>Consent record:</strong> the time you agreed to these terms and which version you saw.</li>
      </ul>
      <p>We collect only what we need. We do not ask for ID numbers or dates of birth.</p>

      <h2>2. Cookies</h2>
      <p>
        We use one cookie that is needed to keep you signed in. It is not used for advertising or tracking.
      </p>

      <h2>3. Who we share it with</h2>
      <p>
        We use trusted service providers (&quot;operators&quot;) to run the service: hosting and storage, email delivery,
        PayFast for payments, our domain registrar partner, and, only if you use the AI logo suggestion, an AI provider that
        receives your business name, category and short description but no contact details. Operators may only use information to provide their
        service to us. We do not sell personal information.
      </p>

      <h2>4. Where it is stored</h2>
      <p>
        We keep information on servers in the location named in our hosting agreement. If any provider processes information
        outside South Africa, we make sure it is bound to protect it to a standard comparable to POPIA.
      </p>

      <h2>5. How long we keep it</h2>
      <ul>
        <li>Account and website content: while your account is open and for 90 days after a plan ends, so you can come back.</li>
        <li>Payment records: for the period the law requires us to keep financial records.</li>
        <li>Enquiries sent through a website: 12 months.</li>
        <li>After that we delete or anonymise the information.</li>
      </ul>

      <h2>6. How we protect it</h2>
      <p>
        Passwords are hashed, traffic is encrypted, each business&apos;s data is separated from others, staff access is
        limited and logged, and sensitive values are encrypted. If personal information is ever accessed without permission
        we will tell the Information Regulator and the people affected as the law requires.
      </p>

      <h2>7. Your rights</h2>
      <p>
        You can ask us to show you what we hold about you, correct it, or delete it, and you can object to how we use it or
        withdraw your consent. Email {COMPANY.email} and we will reply within 7 days. Some information must be kept by law.
        If you are unhappy with our answer you can complain to the Information Regulator at{" "}
        <a href="https://inforegulator.org.za" rel="noreferrer">inforegulator.org.za</a>.
      </p>

      <h2>8. Customers of your website</h2>
      <p>
        If you collect information from your own customers (orders, enquiries) you are the responsible party for it and we
        process it on your behalf. You should tell your customers what you do with it.
      </p>

      <h2>9. Changes</h2>
      <p>
        If we change this policy in a way that matters, we will email you. See also our <Link href="/terms">terms of service</Link>.
      </p>
    </LegalPage>
  );
}
