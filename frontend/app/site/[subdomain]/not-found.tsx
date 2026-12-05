export default function SiteNotFound() {
  return (
    <div className="site-missing">
      <div className="site-missing-card">
        <span className="page-eyebrow">Website not found</span>
        <h1>This website isn&apos;t available</h1>
        <p>It may not be published yet, or the domain may have changed.</p>
        <a href="https://brightwaydigital.co.za" className="btn btn-secondary">
          Make your own website with Brightway
        </a>
      </div>
    </div>
  );
}
