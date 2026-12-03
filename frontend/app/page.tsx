import Link from "next/link";

export default function Home() {
  return (
    <>
      <section className="hero">
        <h1>
          Turn your business idea into a website you&apos;re proud of
        </h1>
        <p className="lead">
          No design skills. No technical know-how. Just answer a few questions and we&apos;ll build
          your brand and website for you. From R99 per month.
        </p>
        <div style={{ display: "flex", gap: 12, justifyContent: "center", flexWrap: "wrap" }}>
          <Link href="/register" className="btn btn-primary btn-lg" style={{ textDecoration: "none" }}>
            Create my business website
          </Link>
          <a
            href="https://wa.me/27000000000"
            className="btn btn-secondary btn-lg"
            style={{ textDecoration: "none" }}
          >
            Chat to us on WhatsApp
          </a>
        </div>
      </section>

      <section className="container">
        <div className="plans">
          <div className="plan">
            <h3>Starter</h3>
            <div className="price">R99<span style={{ fontSize: "0.9rem", fontWeight: 400 }}>/month</span></div>
            <p>Everything to get online, on a Brightway website address.</p>
          </div>
          <div className="plan">
            <h3>Business</h3>
            <div className="price">R199<span style={{ fontSize: "0.9rem", fontWeight: 400 }}>/month</span></div>
            <p>Your own website address, WhatsApp button and more sections.</p>
          </div>
          <div className="plan">
            <h3>Professional</h3>
            <div className="price">R299<span style={{ fontSize: "0.9rem", fontWeight: 400 }}>/month</span></div>
            <p>Advanced features, search settings and visitor numbers.</p>
          </div>
          <div className="plan">
            <h3>E-commerce</h3>
            <div className="price">R499<span style={{ fontSize: "0.9rem", fontWeight: 400 }}>/month</span></div>
            <p>Products, orders and everything a shop needs online.</p>
          </div>
        </div>
      </section>

      <section className="container" style={{ textAlign: "center", padding: "48px 20px" }}>
        <h2 style={{ fontSize: "1.6rem" }}>How it works</h2>
        <div style={{ display: "grid", gap: 16, gridTemplateColumns: "repeat(auto-fit, minmax(220px, 1fr))", marginTop: 24 }}>
          <div className="card">
            <h3>1. Tell us about your business</h3>
            <p>A few simple questions. Nothing technical.</p>
          </div>
          <div className="card">
            <h3>2. We create your brand</h3>
            <p>A logo, colours and fonts that fit your type of business.</p>
          </div>
          <div className="card">
            <h3>3. Publish your website</h3>
            <p>Change anything you like, then share it with the world.</p>
          </div>
        </div>
      </section>
    </>
  );
}
