import type { Metadata } from "next";
import Link from "next/link";
import LegalPage from "@/components/legal/LegalPage";
import { COMPANY } from "@/lib/legal";
export const metadata: Metadata = { title: "Terms of service | Brightway Digital" };
export default function TermsPage() {
  return (
    <LegalPage title="Terms of service">
      <p>
        These terms are an agreement between you and {COMPANY.registeredName} (registration number {COMPANY.registration}),
        trading as {COMPANY.name} (&quot;we&quot;, &quot;us&quot;). By creating an account you agree to them and to our{" "}
        <Link href="/privacy">privacy policy</Link>.
      </p>

      <h2>1. What we provide</h2>
      <p>
        {COMPANY.name} lets you design a logo and colours, build a website, publish it, connect or buy a domain name and,
        on the E-commerce plan, take orders from your customers. Building and previewing is free. Publishing needs a free
        trial or a paid plan.
      </p>

      <h2>2. Your account</h2>
      <ul>
        <li>You must give correct details and keep your password private. You are responsible for what happens under your account.</li>
        <li>You must be 18 or older, or have a parent or guardian agree for you.</li>
        <li>Tell us straight away if you think someone else has used your account.</li>
      </ul>

      <h2>3. Plans, trials and payment</h2>
      <ul>
        <li>Each website has its own plan. Prices are shown in rand and include VAT where VAT applies.</li>
        <li>A free trial ends on the date shown. Your website goes offline when the trial ends unless you choose a paid plan.</li>
        <li>Paid plans renew every month until you cancel. You can cancel at any time and the plan stays active until the end of the period you paid for.</li>
        <li>If a payment fails we give you a short grace period, then the website is paused. Your content is kept for a limited time so you can reactivate it.</li>
        <li>Price changes apply to new customers straight away. We will tell you before a change affects your plan.</li>
        <li>Payments are handled by PayFast. We never see or store your card details.</li>
      </ul>

      <h2>4. Domain names</h2>
      <p>
        When you buy a domain through us, it is registered in your name and you are the registrant. The registry and our
        registrar partner have their own rules, which you must also follow. Domains renew yearly at the price shown when you
        buy. If you do not pay for a renewal the domain may be lost. Connecting a domain you already own does not transfer it to us.
      </p>

      <h2>5. Your content</h2>
      <ul>
        <li>You own your content: your text, pictures, logo and products. You give us permission to store, display and publish it so that we can run your website.</li>
        <li>You promise that you have the right to use everything you upload and that it does not break the law or anyone else&apos;s rights.</li>
        <li>You may not publish anything illegal, hateful, misleading, harmful, or that infringes someone&apos;s copyright or trademark. Pictures of other people need their permission.</li>
      </ul>

      <h2>6. Online shops</h2>
      <p>
        If you run a shop, the sale is between you and your customer. We provide the tools only. You are responsible for
        your products, prices, delivery, refunds, consumer-protection duties and tax. Customers pay you directly by EFT,
        cash or through your own PayFast account. We are not a party to those payments and do not hold your customers&apos; money.
      </p>

      <h2>7. Acceptable use and suspension</h2>
      <p>
        We may pause or remove a website, or close an account, if it breaks these terms, puts others at risk, or is the
        subject of a valid legal complaint. Where we can, we will tell you why and give you a chance to fix it first.
      </p>

      <h2>8. Availability</h2>
      <p>
        We work hard to keep your website online but cannot promise it will never be interrupted. Planned maintenance and
        problems outside our control (for example internet or power failures, or our providers) may cause downtime.
      </p>

      <h2>9. Our responsibility</h2>
      <p>
        To the extent the law allows, we are not liable for lost profits or indirect losses, and our total liability to you
        for anything connected to the service is limited to the amount you paid us in the 3 months before the problem.
        Nothing in these terms takes away rights you have under the Consumer Protection Act or other laws that cannot be excluded.
      </p>

      <h2>10. Ending the agreement</h2>
      <p>
        You can close your account at any time. We may end the service with reasonable notice. After an account ends we
        keep your data for a limited time and then delete it, as explained in the privacy policy.
      </p>

      <h2>11. Changes</h2>
      <p>
        We may update these terms. If a change matters to you we will email you before it applies. Using the service after
        that means you accept the new terms.
      </p>

      <h2>12. Law and contact</h2>
      <p>
        These terms are governed by the laws of South Africa. Questions or complaints: {COMPANY.email}. Our address is{" "}
        {COMPANY.address}.
      </p>
    </LegalPage>
  );
}
