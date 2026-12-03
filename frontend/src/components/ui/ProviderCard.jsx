const LOGO_BASE = "https://cdn.jsdelivr.net/gh/glincker/thesvg@main/public/icons";

export const providerLogoUrls = {
  AWS: `${LOGO_BASE}/aws/default.svg`,
  "Amazon Web Services": `${LOGO_BASE}/aws/default.svg`,
  "Microsoft Azure": "https://commons.wikimedia.org/wiki/Special:Redirect/file/Microsoft_icon.svg",
  "Google Cloud": `${LOGO_BASE}/google-cloud/default.svg`,
  "Oracle Cloud": `${LOGO_BASE}/oracle/default.svg`,
  "IBM Cloud": `${LOGO_BASE}/ibm/default.svg`,
  DigitalOcean: `${LOGO_BASE}/digitalocean/default.svg`,
  "Akamai Cloud": `${LOGO_BASE}/akamai/default.svg`,
  "Alibaba Cloud": `${LOGO_BASE}/alibaba-cloud/default.svg`,
};

export default function ProviderCard({ provider, onClick }) {
  const logoUrl = providerLogoUrls[provider.name];

  return (
    <article className="cw-provider-card">
      <div className={`cw-provider-logo ${provider.className}`}>
        {logoUrl ? (
          <img src={logoUrl} alt={`${provider.name} logo`} className="cw-provider-logo-image" loading="lazy" />
        ) : (
          provider.icon
        )}
      </div>

      <h3>{provider.name}</h3>
      <p>{provider.description}</p>

      <button type="button" className="cw-text-button" onClick={onClick}>
        Explore provider <span>→</span>
      </button>
    </article>
  );
}
