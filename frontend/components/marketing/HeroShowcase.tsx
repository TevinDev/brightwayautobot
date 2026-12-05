import Image from "next/image";

// Decorative example of a customer website built on Brightway, used in the home page hero.
// Photos are from Pexels (free for commercial use); sources are listed in IMAGE_CREDITS.md.

const MENU = [
  { img: "/showcase/dish-jollof.jpg", name: "Jollof rice and plantain", note: "Spicy tomato rice", price: "R75" },
  { img: "/showcase/dish-stew.jpg", name: "Beef stew", note: "With potatoes and greens", price: "R70" },
  { img: "/showcase/dish-curry.jpg", name: "Bean curry", note: "With rice and coriander", price: "R60" },
];

function WhatsAppGlyph() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <path
        fill="currentColor"
        d="M12 2a10 10 0 0 0-8.6 15.1L2 22l5-1.3A10 10 0 1 0 12 2Zm0 18.2c-1.5 0-3-.4-4.2-1.2l-.3-.2-3 .8.8-2.9-.2-.3A8.2 8.2 0 1 1 12 20.2Zm4.5-6.1c-.2-.1-1.5-.7-1.7-.8-.2-.1-.4-.1-.6.1l-.8 1c-.1.2-.3.2-.5.1a6.7 6.7 0 0 1-3.3-2.9c-.3-.4.2-.4.7-1.3.1-.2 0-.3 0-.4l-.8-1.8c-.2-.5-.4-.4-.6-.4h-.5a1 1 0 0 0-.7.3 3 3 0 0 0-.9 2.2c0 1.3.9 2.5 1 2.7.1.2 1.8 2.8 4.4 3.9 1.6.7 2.3.8 3.1.6.5-.1 1.5-.6 1.7-1.2.2-.6.2-1.1.2-1.2-.1-.1-.3-.2-.5-.3Z"
      />
    </svg>
  );
}

export default function HeroShowcase() {
  return (
    <div className="sc" aria-hidden="true">
      <div className="sc-browser">
        <div className="sc-bar">
          <span className="sc-dot" />
          <span className="sc-dot" />
          <span className="sc-dot" />
          <div className="sc-url">
            <svg viewBox="0 0 24 24" className="sc-lock">
              <path fill="currentColor" d="M7 10V7a5 5 0 0 1 10 0v3h1a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1h1Zm2 0h6V7a3 3 0 0 0-6 0v3Z" />
            </svg>
            kasikitchen.co.za
          </div>
        </div>

        <div className="sc-site">
          <div className="sc-nav">
            <div className="sc-brand">
              <span className="sc-mark">KK</span>
              <span>Kasi Kitchen</span>
            </div>
            <div className="sc-links">
              <span>Menu</span>
              <span>About</span>
              <span>Contact</span>
            </div>
          </div>

          <div className="sc-hero">
            <div className="sc-hero-text">
              <span className="sc-eyebrow">Soweto · Family kitchen</span>
              <span className="sc-h1">Home-cooked meals, made fresh every day</span>
              <span className="sc-p">Lunch plates, platters and catering for your events.</span>
              <div className="sc-buttons">
                <span className="sc-btn">See the menu</span>
                <span className="sc-btn sc-btn-wa">
                  <WhatsAppGlyph /> WhatsApp us
                </span>
              </div>
            </div>
            <div className="sc-hero-photo">
              <Image src="/showcase/hero-owner.jpg" alt="" fill sizes="220px" priority />
            </div>
          </div>

          <div className="sc-menu">
            <div className="sc-menu-head">
              <span className="sc-h2">Today&apos;s menu</span>
              <span className="sc-open">
                <i /> Open today 08:00–18:00
              </span>
            </div>
            <div className="sc-dishes">
              {MENU.map((m) => (
                <div className="sc-dish" key={m.name}>
                  <div className="sc-dish-photo">
                    <Image src={m.img} alt="" fill sizes="160px" />
                    <span className="sc-price">{m.price}</span>
                  </div>
                  <div className="sc-dish-info">
                    <span className="sc-dish-name">{m.name}</span>
                    <span className="sc-dish-note">{m.note}</span>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>

      <div className="sc-phone">
        <div className="sc-phone-screen">
          <span className="sc-notch" />
          <div className="sc-phone-nav">
            <span className="sc-mark sc-mark-sm">KK</span>
            <span className="sc-phone-menu" />
          </div>
          <div className="sc-phone-hero">
            <Image src="/showcase/phone-stew.jpg" alt="" fill sizes="160px" />
            <div className="sc-phone-hero-text">
              <span className="sc-phone-h">Home-cooked meals</span>
              <span className="sc-phone-p">Fresh every day in Soweto</span>
              <span className="sc-btn sc-btn-sm">See the menu</span>
            </div>
          </div>
          <div className="sc-phone-row">
            <span className="sc-phone-thumb">
              <Image src="/showcase/dish-jollof.jpg" alt="" fill sizes="40px" />
            </span>
            <span>
              <b>Jollof rice</b>
              <small>R75</small>
            </span>
          </div>
          <span className="sc-phone-fab">
            <WhatsAppGlyph />
          </span>
        </div>
      </div>

      <div className="sc-toast">
        <span className="sc-toast-icon">
          <WhatsAppGlyph />
        </span>
        <span className="sc-toast-body">
          <b>New enquiry from your website</b>
          <small>&ldquo;Can I order 4 plates for Saturday?&rdquo;</small>
        </span>
      </div>
    </div>
  );
}
