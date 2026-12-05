import Link from "next/link";
import HeroShowcase from "@/components/marketing/HeroShowcase";
import { supportWhatsappUrl } from "@/lib/contact";

const WHATSAPP_URL = supportWhatsappUrl();

// Keep in sync with the plan wording in the latest backend migration (V15__plan_copy_matches_product.sql).
const plans = [
  {
    name: "Starter",
    code: "starter",
    price: 99,
    blurb: "Everything you need to get online",
    highlights: [
      "A simple website",
      "A free Brightway domain",
      "3 professional designs",
      "Your logo and colours",
      "A contact form that sends messages to you",
      "Set up so Google can find you",
      "AI help to write your website (3 drafts a month)",
    ],
  },
  {
    name: "Business",
    code: "business",
    price: 199,
    blurb: "Your own domain and WhatsApp",
    featured: true,
    highlights: [
      "Everything in Starter",
      "Use your own domain",
      "WhatsApp buttons on your website",
      "6 designs and every colour scheme",
      "Picture gallery and more sections",
      "AI help to write your website (15 drafts a month)",
    ],
  },
  {
    name: "Professional",
    code: "professional",
    price: 299,
    blurb: "Know how your website is doing",
    highlights: [
      "Everything in Business",
      "9 designs, including Premium",
      "See how many people visit",
      "AI help to write your website (30 drafts a month)",
    ],
  },
  {
    name: "E-commerce",
    code: "ecommerce",
    price: 499,
    blurb: "Sell products online",
    highlights: [
      "Everything in Professional",
      "Your own online shop",
      "Customers pay straight into your bank account",
      "Order management",
      "AI help to write your website (50 drafts a month)",
    ],
  },
];
// Line icons (24x24, stroke-based) so the page has no emoji.
const icons = {
  edit: (
    <>
      <path d="M12 20h9" />
      <path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z" />
    </>
  ),
  palette: (
    <>
      <circle cx="13.5" cy="6.5" r="1" />
      <circle cx="17.5" cy="10.5" r="1" />
      <circle cx="8.5" cy="7.5" r="1" />
      <circle cx="6.5" cy="12.5" r="1" />
      <path d="M12 2a10 10 0 0 0 0 20c1.1 0 2-.9 2-2 0-.5-.2-1-.5-1.3-.3-.4-.5-.8-.5-1.3 0-1.1.9-2 2-2h2.4A5.6 5.6 0 0 0 22 9.8C22 5.5 17.5 2 12 2Z" />
    </>
  ),
  chat: <path d="M21 11.5a8.4 8.4 0 0 1-12.2 7.5L3 21l2-5.6A8.4 8.4 0 1 1 21 11.5Z" />,
  phone: (
    <>
      <rect x="6" y="2" width="12" height="20" rx="2" />
      <path d="M11 18h2" />
    </>
  ),
  globe: (
    <>
      <circle cx="12" cy="12" r="10" />
      <path d="M2 12h20" />
      <path d="M12 2a15 15 0 0 1 0 20a15 15 0 0 1 0-20Z" />
    </>
  ),
  shield: (
    <>
      <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z" />
      <path d="m9 12 2 2 4-4" />
    </>
  ),
};

function Icon({ name }: { name: keyof typeof icons }) {
  return (
    <svg
      width="24"
      height="24"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      {icons[name]}
    </svg>
  );
}

const features: { icon: keyof typeof icons; title: string; text: string }[] = [
  { icon: "edit", title: "Change it by tapping", text: "Tap any words or pictures to change them. No code, no design tools." },
  { icon: "palette", title: "A logo made for you", text: "No logo yet? Pick a design, colours and lettering, then download it any time." },
  { icon: "chat", title: "WhatsApp built in", text: "Customers can message you straight from your website on the Business plan." },
  { icon: "phone", title: "Looks great on phones", text: "Every design works on the phones your customers already use." },
  { icon: "globe", title: "Your own address", text: "Start on a free Brightway address, or use your own, like mybusiness.co.za." },
  { icon: "shield", title: "Nothing is deleted", text: "Miss a payment and your site stays up for 7 days. It comes back as soon as you pay." },
];

const faqs = [
  {
    q: "Do I need to know anything technical?",
    a: "No. We ask simple questions and fill in your website for you. You change words and pictures by tapping on them.",
  },
  {
    q: "I do not have a logo. Can you help?",
    a: 'Yes. Choose "Create one for me" and pick a design, colours and lettering. You can download it any time.',
  },
  {
    q: "How much does it cost?",
    a: "Start with a free 7-day trial. No card needed. After that, plans start at R99 per month and prices include VAT. You can change or cancel your plan any time. Cancelling takes effect at the end of the month you have paid for.",
  },
  {
    q: "Can I change my website after it is live?",
    a: "Yes. Change anything and tap Publish when you are happy. Visitors only see your changes after you publish.",
  },
  {
    q: "Who owns my website address if I buy one through you?",
    a: "You do. It is registered in your name, so you can always take it with you.",
  },
];

const industries = ["Salons", "Plumbers", "Restaurants", "Spaza shops", "Builders", "Tutors", "Caterers", "Car washes"];

export default function Home() {
  return (
    <>
      <section className="lp-hero">
        <div className="lp-container lp-hero-grid">
          <div>
            <span className="lp-pill">Websites for South African business</span>
            <h1 className="lp-title">
              Turn your business idea into a website you&apos;re <span className="lp-highlight">proud of</span>
            </h1>
            <p className="lp-lead">
              No design skills. No technical know-how. Answer a few questions and we&apos;ll build your brand and
              website for you.
            </p>
            <div className="lp-actions">
              <Link href="/register" className="btn btn-primary btn-lg">
                Create my business website →
              </Link>
              {WHATSAPP_URL ? (
                <a href={WHATSAPP_URL} className="btn btn-secondary btn-lg">
                  Chat to us on WhatsApp
                </a>
              ) : null}
            </div>
            <ul className="lp-checks">
              <li>Free for 7 days, no card needed</li>
              <li>Then from R99 per month, VAT included</li>
              <li>Cancel any time</li>
              {WHATSAPP_URL ? <li>Help on WhatsApp</li> : null}
            </ul>
          </div>

          <HeroShowcase />
        </div>
      </section>

      <section className="lp-strip">
        <div className="lp-container">
          <p>Made for every kind of local business</p>
          <ul>
            {industries.map((i) => (
              <li key={i}>{i}</li>
            ))}
          </ul>
        </div>
      </section>

      <section id="how" className="lp-section">
        <div className="lp-container">
          <div className="lp-heading">
            <span className="lp-eyebrow">How it works</span>
            <h2>Online in three simple steps</h2>
          </div>
          <ol className="lp-steps">
            <li>
              <span className="lp-step-num">1</span>
              <h3>Tell us about your business</h3>
              <p>A few simple questions. Nothing technical.</p>
            </li>
            <li>
              <span className="lp-step-num">2</span>
              <h3>We create your brand</h3>
              <p>A logo, colours and fonts that fit your type of business.</p>
            </li>
            <li>
              <span className="lp-step-num">3</span>
              <h3>Publish your website</h3>
              <p>Change anything you like, then share it with the world.</p>
            </li>
          </ol>
        </div>
      </section>

      <section className="lp-section lp-section-alt">
        <div className="lp-container">
          <div className="lp-heading">
            <span className="lp-eyebrow">Why Brightway</span>
            <h2>Everything your business needs to look professional</h2>
          </div>
          <div className="lp-features">
            {features.map((f) => (
              <div key={f.title} className="lp-feature">
                <span className="lp-feature-icon">
                  <Icon name={f.icon} />
                </span>
                <h3>{f.title}</h3>
                <p>{f.text}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      <section id="pricing" className="lp-section">
        <div className="lp-container">
          <div className="lp-heading">
            <span className="lp-eyebrow">Pricing</span>
            <h2>Simple monthly plans</h2>
            <p>Try any plan free for 7 days. No card needed. Prices include VAT. Change or cancel any time.</p>
          </div>
          <div className="lp-plans">
            {plans.map((p) => (
              <div key={p.name} className={p.featured ? "lp-plan lp-plan-featured" : "lp-plan"}>
                {p.featured && <span className="lp-plan-badge">Most popular</span>}
                <h3>{p.name}</h3>
                <p className="lp-plan-blurb">{p.blurb}</p>
                <div className="lp-plan-price">
                  R{p.price}
                  <span>/month</span>
                </div>
                <ul>
                  {p.highlights.map((h) => (
                    <li key={h}>{h}</li>
                  ))}
                </ul>
                <Link href={`/register?plan=${p.code}`} className={p.featured ? "btn btn-primary btn-block" : "btn btn-secondary btn-block"}>
                  Try {p.name} free for 7 days
                </Link>
              </div>
            ))}
          </div>
        </div>
      </section>

      <section id="faq" className="lp-section lp-section-alt">
        <div className="lp-container lp-faq-wrap">
          <div className="lp-heading">
            <span className="lp-eyebrow">Questions</span>
            <h2>Good to know</h2>
          </div>
          <div className="lp-faq">
            {faqs.map((f) => (
              <details key={f.q}>
                <summary>{f.q}</summary>
                <p>{f.a}</p>
              </details>
            ))}
          </div>
        </div>
      </section>

      <section className="lp-container">
        <div className="lp-cta">
          <h2>Ready to get your business online?</h2>
          <p>Answer a few questions and see your new website straight away.</p>
          <div className="lp-actions">
            <Link href="/register" className="btn btn-primary btn-lg">
              Start my website
            </Link>
            {WHATSAPP_URL ? (
              <a href={WHATSAPP_URL} className="btn btn-lg lp-btn-outline-light">
                Ask us on WhatsApp
              </a>
            ) : null}
          </div>
        </div>
      </section>
    </>
  );
}
