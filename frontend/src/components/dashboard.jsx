import { useCallback, useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { Bookmark, Bell, Sparkles, History, Layers } from "lucide-react";
import SetupGuide from "./setupguide.jsx";
import OverviewPage from "./overview/OverviewPage.jsx";
import RecommendationsPage from "./recommendations/RecommendationsPage.jsx";
import AiArchitectPage from "./ai/AiArchitectPage.jsx";
import HistoryPage from "./history/HistoryPage.jsx";
import CostEstimatorPage from "./cost/CostEstimatorPage.jsx";
import FinOpsLabPage from "./finops/FinOpsLabPage.jsx";
import { PROVIDERS } from "./providers/providersData.js";
import {
  PageHeading,
  SectionHeading,
  ProviderCard,
  Field,
  EmptyState,
} from "./ui/index.js";
import {
  clearSession,
  deleteAccount,
  deleteSavedRecommendationApi,
  getCurrencies,
  getOptions,
  getSavedRecommendations,
  recommend,
  saveRecommendationApi,
  syncLivePricing,
} from "../api/client.js";
import {
  DEFAULT_OPTIONS,
  DEFAULT_WEIGHTS,
  INITIAL_REC_FORM,
  buildRecommendationRequest,
  requestToForm,
  validateRecommendationRequest,
} from "../lib/options.js";
import { decodeShare } from "../utils/shareLink.js";
import {
  DEFAULT_CURRENCIES,
  formatUSD,
  getActiveCurrency,
  setActiveCurrency,
  setCurrencyCatalog,
} from "../lib/format.js";
import "./dashboard.css";

const navItems = [
  { id: "overview", icon: "▦", labelKey: "Overview" },
  { id: "ai-architect", icon: <Sparkles size={19} />, labelKey: "AI Architect" },
  { id: "recommendations", icon: "✧", labelKey: "Recommendations" },
  { id: "comparison", icon: "⇄", labelKey: "Compare Providers" },
  { id: "cost", icon: "$", labelKey: "Cost Estimator" },
  { id: "finops", icon: <Layers size={19} />, labelKey: "FinOps Lab" },
  { id: "history", icon: <History size={19} />, labelKey: "History" },
  { id: "saved", icon: <Bookmark size={19} />, labelKey: "Saved Recommendations" },
  { id: "settings", icon: "⚙", labelKey: "Settings" },
];

export default function Dashboard({ user, onLogout }) {
  const { t } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();

  const [theme, setTheme] = useState(
    () => localStorage.getItem("cloudwiseTheme") || "light"
  );
  const [currency, setCurrency] = useState(() => getActiveCurrency());
  const [currencies, setCurrencies] = useState(DEFAULT_CURRENCIES);
  const [fxSource, setFxSource] = useState("reference");
  const [page, setPage] = useState("overview");
  const [selectedProvider, setSelectedProvider] = useState(null);
  const [setupProvider, setSetupProvider] = useState(null);
  const [menuOpen, setMenuOpen] = useState(false);
  const [notificationsOpen, setNotificationsOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [toast, setToast] = useState("");
  const toastTimerRef = useRef(null);

  const [options, setOptions] = useState(DEFAULT_OPTIONS);
  const [recForm, setRecForm] = useState(INITIAL_REC_FORM);
  const [weights, setWeights] = useState(DEFAULT_WEIGHTS);
  const [recResponse, setRecResponse] = useState(null);
  const [recLoading, setRecLoading] = useState(false);
  const [recError, setRecError] = useState(null);
  const [statsRefreshKey, setStatsRefreshKey] = useState(0);
  const [deleteConfirmOpen, setDeleteConfirmOpen] = useState(false);
  const [deletePassword, setDeletePassword] = useState("");
  const [deleteLoading, setDeleteLoading] = useState(false);
  const [deleteError, setDeleteError] = useState("");

  const recAbortRef = useRef(null);

  const userKey = (user?.email || user?.name || "guest").toLowerCase();
  const savedStorageKey = `cloudwiseSaved:${userKey}`;
  const notificationStorageKey = `cloudwiseNotifications_${userKey}`;

  const [saved, setSaved] = useState([]);
  const [syncingPrices, setSyncingPrices] = useState(false);

  const [notifications, setNotifications] = useState(() => {
    try {
      return JSON.parse(localStorage.getItem(notificationStorageKey) || "[]");
    } catch {
      return [];
    }
  });

  // Load saved recommendations from MySQL/backend database
  useEffect(() => {
    let cancelled = false;
    getSavedRecommendations()
      .then((rows) => {
        if (cancelled || !Array.isArray(rows)) return;
        setSaved(
          rows.map((r) => ({
            id: r.id,
            name: r.provider_name,
            date: r.created_at
              ? new Date(r.created_at).toLocaleDateString()
              : new Date().toLocaleDateString(),
            details: {
              id: r.provider_id,
              provider: r.provider_name,
              service: r.service,
              workload: r.workload,
              monthly_cost: r.monthly_cost_usd,
              score: r.score,
              budget: r.budget,
              cpu: r.cpu,
              ram: r.ram,
              storage: r.storage,
              traffic: r.traffic,
              priority: r.priority,
              region: r.region,
              commitment: r.commitment,
            },
          }))
        );
      })
      .catch(() => {
        if (!cancelled) setSaved([]);
      });
    try {
      setNotifications(JSON.parse(localStorage.getItem(notificationStorageKey) || "[]"));
    } catch {
      setNotifications([]);
    }
    return () => {
      cancelled = true;
    };
  }, [userKey, notificationStorageKey]);

  useEffect(() => {
    localStorage.setItem(notificationStorageKey, JSON.stringify(notifications));
  }, [notifications, notificationStorageKey]);

  const showToast = useCallback((message) => {
    setToast(message);
    clearTimeout(toastTimerRef.current);
    toastTimerRef.current = setTimeout(() => setToast(""), 3000);
  }, []);

  const addNotification = useCallback((notification) => {
    setNotifications((previous) => [
      {
        id: `${Date.now()}-${Math.random()}`,
        ...notification,
        read: false,
        time: new Date().toLocaleString(),
      },
      ...previous,
    ]);
  }, []);

  useEffect(() => {
    const welcomeKey = `cloudwiseWelcomeShown_${userKey}`;
    if (!localStorage.getItem(welcomeKey)) {
      localStorage.setItem(welcomeKey, "true");
      addNotification({
        type: "welcome",
        title: "Welcome to CloudWise!",
        message:
          "Explore cloud recommendations, try the AI Architect, and compare 8 cloud providers.",
      });
    }
  }, [userKey, addNotification]);

  useEffect(() => {
    document.documentElement.setAttribute("data-theme", theme);
  }, [theme]);

  // Fetch backend option metadata (falls back to DEFAULT_OPTIONS silently)
  useEffect(() => {
    let cancelled = false;
    getOptions()
      .then((data) => {
        if (!cancelled && data && typeof data === "object") {
          setOptions({ ...DEFAULT_OPTIONS, ...data });
        }
      })
      .catch(() => {
        // Offline / cold-start fallback already populated
      });
    getCurrencies()
      .then((data) => {
        if (!cancelled && Array.isArray(data?.currencies) && data.currencies.length > 0) {
          setCurrencyCatalog(data.currencies);
          setCurrencies(data.currencies);
          setFxSource(data.source || "reference");
        }
      })
      .catch(() => {
        // Fallback reference exchange rates already active.
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const handleCurrencyChange = (nextCode) => {
    const resolved = setActiveCurrency(nextCode);
    setCurrency(resolved);
    showToast(`Display currency switched to ${resolved}`);
  };

  const runRecommendations = useCallback(async (targetForm, targetWeights) => {
    const payload = buildRecommendationRequest(targetForm, targetWeights);
    const validationError = validateRecommendationRequest(payload);
    if (validationError) {
      setRecError(validationError);
      return;
    }

    recAbortRef.current?.abort();
    const controller = new AbortController();
    recAbortRef.current = controller;

    setRecLoading(true);
    setRecError(null);

    try {
      const data = await recommend(payload, { signal: controller.signal });
      setRecResponse(data);
      setStatsRefreshKey((k) => k + 1);
    } catch (err) {
      if (err?.name === "AbortError") return;
      setRecError(err);
    } finally {
      if (recAbortRef.current === controller) {
        setRecLoading(false);
      }
    }
  }, []);

  // Handle ?share= deep link on load (survives login redirect)
  const shareHandledRef = useRef(false);
  useEffect(() => {
    if (shareHandledRef.current) return;
    const shareParam = searchParams.get("share");
    if (!shareParam) return;

    shareHandledRef.current = true;
    const decoded = decodeShare(shareParam);
    if (!decoded) {
      showToast("The shared recommendation link was invalid.");
      return;
    }

    const nextForm = requestToForm(decoded);
    const nextWeights = decoded.weights
      ? { ...DEFAULT_WEIGHTS, ...decoded.weights }
      : DEFAULT_WEIGHTS;

    setRecForm(nextForm);
    setWeights(nextWeights);
    setPage("recommendations");

    const nextParams = new URLSearchParams(searchParams);
    nextParams.delete("share");
    setSearchParams(nextParams, { replace: true });

    runRecommendations(nextForm, nextWeights);
  }, [searchParams, setSearchParams, runRecommendations, showToast]);

  const handleThemeChange = (newTheme) => {
    setTheme(newTheme);
    localStorage.setItem("cloudwiseTheme", newTheme);
  };

  const changePage = (id) => {
    setPage(id);
    setMenuOpen(false);
    setRecError(null);
  };

  const openProvider = (provider) => {
    setSelectedProvider(provider);
    setPage("provider-details");
    setMenuOpen(false);
  };

  const handleRecFormChange = (event) => {
    const { name, value } = event.target;
    setRecForm((old) => ({ ...old, [name]: value }));
  };

  const handleFineTuneFromRequirements = (requirements) => {
    const nextForm = requestToForm(requirements || {});
    setRecForm(nextForm);
    setPage("recommendations");
    runRecommendations(nextForm, weights);
  };

  const isRecommendationSaved = (item) =>
    saved.some(
      (entry) =>
        entry.details?.provider === item.provider &&
        entry.details?.service === item.service &&
        entry.details?.workload === (item.workload || recForm.workload)
    );

  const handleSaveToggle = async (item) => {
    const enriched = {
      ...item,
      workload: item.workload || recForm.workload,
    };

    const existing = saved.find(
      (entry) =>
        entry.details?.provider === enriched.provider &&
        entry.details?.service === enriched.service &&
        entry.details?.workload === enriched.workload
    );

    if (existing) {
      try {
        await deleteSavedRecommendationApi(existing.id);
        setSaved((prev) => prev.filter((entry) => entry.id !== existing.id));
        showToast(`Removed ${enriched.provider} from saved`);
      } catch (err) {
        showToast(err?.message || "Failed to remove saved item.");
      }
      return;
    }

    const name = enriched.provider || enriched.provider_name || enriched.name || "Cloud option";
    try {
      const created = await saveRecommendationApi({
        provider_id: enriched.id || name.toLowerCase().replace(/\s+/g, "-"),
        provider_name: name,
        service: enriched.service || "Compute",
        workload: enriched.workload || "Web Application",
        monthly_cost_usd: Number(enriched.monthly_cost ?? 0),
        score: Number(enriched.score ?? 0),
        budget: Number(recForm.budget || 300),
        cpu: Number(recForm.cpu || 4),
        ram: Number(recForm.ram || 16),
        storage: Number(recForm.storage || 100),
        traffic: recForm.traffic || "Medium",
        priority: recForm.priority || "Balanced",
        region: recForm.region || "Global",
        commitment: recForm.commitment || "On-demand",
      });
      setSaved((old) => [
        {
          id: created.id,
          name: created.provider_name,
          details: enriched,
          date: created.created_at
            ? new Date(created.created_at).toLocaleDateString()
            : new Date().toLocaleDateString(),
        },
        ...old,
      ]);

      addNotification({
        type: "saved",
        title: "Recommendation saved",
        message: `${name} has been saved to your database account.`,
      });
      showToast(`Saved ${name} to database`);
    } catch (err) {
      showToast(err?.message || "Failed to save recommendation.");
    }
  };

  const handleSyncLivePrices = async () => {
    setSyncingPrices(true);
    try {
      const res = await syncLivePricing();
      showToast(res?.message || "Synced live cloud prices.");
    } catch (err) {
      showToast(err?.message || "Unable to sync live prices right now.");
    } finally {
      setSyncingPrices(false);
    }
  };

  const markAllNotificationsRead = () => {
    setNotifications((previous) =>
      previous.map((notification) => ({ ...notification, read: true }))
    );
  };

  const title =
    page === "provider-details"
      ? selectedProvider?.name || t("providerDetails")
      : t(navItems.find((item) => item.id === page)?.labelKey || "Overview");

  if (setupProvider) {
    return (
      <SetupGuide
        provider={setupProvider}
        onBack={() => setSetupProvider(null)}
      />
    );
  }

  return (
    <div className="cw-layout">
      {menuOpen && (
        <button
          type="button"
          className="cw-overlay"
          aria-label="Close navigation"
          onClick={() => setMenuOpen(false)}
        />
      )}

      <aside className={`cw-sidebar ${menuOpen ? "cw-sidebar-open" : ""}`}>
        <a href="/" className="cw-brand">
          <span className="cw-brand-icon">☁</span>
          <span>
            Cloud<span className="cw-brand-accent">Wise</span>
          </span>
        </a>

        <p className="cw-nav-label">WORKSPACE</p>

        <nav className="cw-nav">
          {navItems.map((item) => (
            <button
              type="button"
              key={item.id}
              className={`cw-nav-item ${page === item.id ? "active" : ""}`}
              onClick={() => changePage(item.id)}
            >
              <span className="cw-nav-icon">{item.icon}</span>
              <span>{t(item.labelKey)}</span>

              {item.id === "saved" && saved.length > 0 && (
                <span className="cw-count">{saved.length}</span>
              )}
            </button>
          ))}
        </nav>

        <div className="cw-sidebar-bottom">
          <div className="cw-user">
            <button
              type="button"
              className="cw-logout-button"
              onClick={onLogout}
            >
              Logout
            </button>
          </div>
        </div>
      </aside>

      <div className="cw-main">
        <header className="cw-topbar">
          <button
            type="button"
            className="cw-menu-toggle"
            aria-label="Open navigation"
            onClick={() => setMenuOpen(true)}
          >
            ☰
          </button>

          <div className="cw-breadcrumb">
            <span>CloudWise</span>
            <span>/</span>
            <strong>{title}</strong>
          </div>

          <div className="cw-topbar-actions">
            <select
              className="cw-currency-select"
              aria-label="Display currency"
              title="Switch display currency"
              value={currency}
              onChange={(e) => handleCurrencyChange(e.target.value)}
            >
              {currencies.map((c) => (
                <option key={c.code} value={c.code}>
                  {c.symbol} {c.code}
                </option>
              ))}
            </select>

            <div className="cw-notification-wrapper">
              <button
                type="button"
                className="cw-topbar-icon cw-notification-button"
                aria-label="Notifications"
                title="Notifications"
                onClick={() => setNotificationsOpen((prev) => !prev)}
              >
                <Bell size={21} strokeWidth={1.8} />
                {notifications.some((item) => !item.read) && (
                  <span className="cw-notification-dot" />
                )}
              </button>

              {notificationsOpen && (
                <div className="cw-notification-dropdown">
                  <div className="cw-notification-heading">
                    <strong>Notifications</strong>
                    <button type="button" onClick={markAllNotificationsRead}>
                      Mark all read
                    </button>
                  </div>

                  {notifications.length === 0 ? (
                    <div className="cw-notification-empty">
                      <span>🔔</span>
                      <p>You're all caught up!</p>
                      <small>No notifications yet.</small>
                    </div>
                  ) : (
                    <div className="cw-notification-list">
                      {notifications.map((notification) => (
                        <div
                          key={notification.id}
                          className={`cw-notification-item ${
                            notification.read ? "is-read" : "is-unread"
                          }`}
                        >
                          <span className="cw-notification-symbol">
                            {notification.type === "budget"
                              ? "💰"
                              : notification.type === "saved"
                                ? "🔖"
                                : notification.type === "recommendation"
                                  ? "☁️"
                                  : "👋"}
                          </span>
                          <div>
                            <strong>{notification.title}</strong>
                            <p>{notification.message}</p>
                            <small>{notification.time}</small>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </div>

            <div className="cw-profile-wrapper">
              <button
                type="button"
                className="cw-topbar-profile"
                aria-label="Open profile menu"
                title={user?.name || user?.email || "Profile"}
                onClick={() => setProfileOpen((prev) => !prev)}
              >
                {(user?.name || user?.email || "U").trim().charAt(0).toUpperCase()}
              </button>

              {profileOpen && (
                <div className="cw-profile-dropdown">
                  <div className="cw-profile-details">
                    <strong>{user?.name || "CloudWise User"}</strong>
                    <span>{user?.email || "Email not available"}</span>
                  </div>

                  <div className="cw-profile-divider" />

                  <button
                    type="button"
                    className="cw-switch-account"
                    onClick={() => {
                      setProfileOpen(false);
                      onLogout?.();
                    }}
                  >
                    <span>＋</span>
                    Sign in with another account
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>

        <main className="cw-content" key={currency}>
          {page === "overview" && (
            <OverviewPage
              savedCount={saved.length}
              onNavigate={changePage}
              statsRefreshKey={statsRefreshKey}
            />
          )}

          {page === "ai-architect" && (
            <AiArchitectPage
              userKey={userKey}
              onFineTune={handleFineTuneFromRequirements}
              onRunComplete={() => setStatsRefreshKey((k) => k + 1)}
              onToast={showToast}
            />
          )}

          {page === "recommendations" && (
            <RecommendationsPage
              form={recForm}
              onFormChange={handleRecFormChange}
              weights={weights}
              onWeightsChange={setWeights}
              options={options}
              response={recResponse}
              loading={recLoading}
              error={recError}
              onRun={runRecommendations}
              onSaveToggle={handleSaveToggle}
              isSaved={isRecommendationSaved}
              onSetup={(providerName) => setSetupProvider(providerName)}
              onToast={showToast}
            />
          )}

          {page === "history" && (
            <HistoryPage
              onRerun={handleFineTuneFromRequirements}
              onNavigate={changePage}
              onHistoryChanged={() => setStatsRefreshKey((k) => k + 1)}
              refreshKey={statsRefreshKey}
            />
          )}

          {page === "cost" && (
            <CostEstimatorPage commitments={options.commitments} />
          )}

          {page === "provider-details" && selectedProvider && (
            <>
              <button
                type="button"
                className="cw-button cw-outline provider-back-button"
                onClick={() => changePage("comparison")}
              >
                ← Back to Compare Providers
              </button>

              <section className="provider-detail-hero">
                <div className={`cw-provider-logo ${selectedProvider.className}`}>
                  {selectedProvider.icon}
                </div>

                <div className="provider-detail-intro">
                  <p className="cw-eyebrow">CLOUD PROVIDER PROFILE</p>
                  <h1>{selectedProvider.name}</h1>
                  <p>{selectedProvider.description}</p>
                </div>

                <a
                  className="cw-button cw-primary provider-website-button"
                  href={selectedProvider.website}
                  target="_blank"
                  rel="noreferrer"
                >
                  Official website ↗
                </a>
              </section>

              <section className="cw-panel provider-overview-panel">
                <SectionHeading
                  title="Provider overview"
                  description={`Get to know ${selectedProvider.name}.`}
                />
                <p className="provider-overview-text">{selectedProvider.overview}</p>
                <div className="provider-best-for">
                  <strong>Best suited for</strong>
                  <p>{selectedProvider.bestFor}</p>
                </div>
              </section>

              <SectionHeading
                title="Key cloud services"
                description="Explore commonly used services across different categories."
              />

              <div className="provider-services-grid">
                {selectedProvider.services.map((service) => (
                  <article className="cw-panel provider-service-card" key={service.name}>
                    <span className="provider-service-category">{service.category}</span>
                    <h3>{service.name}</h3>
                    <p>{service.description}</p>
                  </article>
                ))}
              </div>

              <div className="provider-detail-columns">
                <section className="cw-panel provider-info-panel">
                  <SectionHeading
                    title="Main advantages"
                    description="Strengths to consider when comparing providers."
                  />
                  <ul className="provider-benefit-list">
                    {selectedProvider.advantages.map((advantage) => (
                      <li key={advantage}>
                        <span className="provider-check">✓</span>
                        {advantage}
                      </li>
                    ))}
                  </ul>
                </section>

                <section className="cw-panel provider-info-panel">
                  <SectionHeading
                    title="Common use cases"
                    description="Examples of workloads this platform can support."
                  />
                  <ul className="provider-benefit-list">
                    {selectedProvider.useCases.map((useCase) => (
                      <li key={useCase}>
                        <span className="provider-check">✓</span>
                        {useCase}
                      </li>
                    ))}
                  </ul>
                </section>
              </div>

              <section className="cw-panel provider-pricing-panel">
                <div className="provider-pricing-icon">$</div>
                <div>
                  <h2>Understanding pricing</h2>
                  <p>{selectedProvider.pricing}</p>
                  <p className="cw-muted">
                    This is a general overview, not a live price quote. Check the provider's
                    pricing calculator before making a purchasing decision.
                  </p>
                  <a
                    className="cw-text-button"
                    href={selectedProvider.calculator || selectedProvider.website}
                    target="_blank"
                    rel="noreferrer"
                  >
                    Open pricing calculator ↗
                  </a>
                </div>
              </section>

              <div className="provider-detail-footer">
                <button
                  type="button"
                  className="cw-button cw-outline"
                  onClick={() => changePage("comparison")}
                >
                  ← Compare all providers
                </button>

                <button
                  type="button"
                  className="cw-button cw-primary"
                  onClick={() => changePage("recommendations")}
                >
                  Get cloud recommendations →
                </button>
              </div>
            </>
          )}

          {page === "comparison" && (
            <>
              <PageHeading
                title="Compare providers"
                description="Verified catalog stored in MySQL with live real-time pricing sync from Microsoft Azure Retail Prices API."
                action={
                  <button
                    type="button"
                    className="cw-button cw-primary cw-btn-sm"
                    onClick={handleSyncLivePrices}
                    disabled={syncingPrices}
                  >
                    {syncingPrices ? "Syncing live prices…" : "↻ Sync Live Azure Prices"}
                  </button>
                }
              />

              <div className="cw-provider-grid">
                {PROVIDERS.map((provider) => (
                  <ProviderCard
                    key={provider.name}
                    provider={provider}
                    onClick={() => openProvider(provider)}
                  />
                ))}
              </div>

              <div className="cw-panel cw-table-panel">
                <SectionHeading
                  title="Platform capabilities"
                  description="General service overview, not a live benchmark."
                />

                <div className="cw-table-wrap">
                  <table className="cw-table">
                    <thead>
                      <tr>
                        <th>Capability</th>
                        <th>AWS</th>
                        <th>Azure</th>
                        <th>Google Cloud</th>
                        <th>Oracle Cloud</th>
                        <th>IBM Cloud</th>
                        <th>DigitalOcean</th>
                        <th>Akamai Cloud</th>
                        <th>Alibaba Cloud</th>
                      </tr>
                    </thead>
                    <tbody>
                      <tr>
                        <td>Compute</td>
                        <td>Amazon EC2</td>
                        <td>Azure Virtual Machines</td>
                        <td>Compute Engine</td>
                        <td>OCI Compute</td>
                        <td>Virtual Servers</td>
                        <td>Droplets</td>
                        <td>Cloud Compute</td>
                        <td>Elastic Compute Service</td>
                      </tr>
                      <tr>
                        <td>Object storage</td>
                        <td>Amazon S3</td>
                        <td>Blob Storage</td>
                        <td>Cloud Storage</td>
                        <td>Object Storage</td>
                        <td>Cloud Object Storage</td>
                        <td>Spaces</td>
                        <td>Object Storage</td>
                        <td>Object Storage Service</td>
                      </tr>
                      <tr>
                        <td>Kubernetes</td>
                        <td>Amazon EKS</td>
                        <td>AKS</td>
                        <td>Google Kubernetes Engine</td>
                        <td>OKE</td>
                        <td>Red Hat OpenShift</td>
                        <td>Kubernetes</td>
                        <td>Kubernetes Engine</td>
                        <td>Container Service for Kubernetes</td>
                      </tr>
                      <tr>
                        <td>AI services</td>
                        <td>Amazon SageMaker</td>
                        <td>Azure AI Foundry</td>
                        <td>Vertex AI</td>
                        <td>OCI AI Services</td>
                        <td>watsonx</td>
                        <td>Gradient AI</td>
                        <td>GPU Compute</td>
                        <td>PAI</td>
                      </tr>
                      <tr>
                        <td>Managed databases</td>
                        <td>Amazon RDS</td>
                        <td>Azure SQL Database</td>
                        <td>Cloud SQL</td>
                        <td>Autonomous Database</td>
                        <td>IBM Cloud Databases</td>
                        <td>Managed Databases</td>
                        <td>Managed Databases</td>
                        <td>ApsaraDB</td>
                      </tr>
                    </tbody>
                  </table>
                </div>

                <p className="cw-disclaimer">
                  Pricing and service availability vary by region and configuration.
                </p>
              </div>
            </>
          )}

          {page === "finops" && (
            <FinOpsLabPage options={options} onNotify={showToast} />
          )}

          {page === "saved" && (
            <>
              <PageHeading
                eyebrow="YOUR COLLECTION"
                title="Saved recommendations"
                description={`Review cloud options saved in the database for ${user?.email || "your account"}.`}
              />

              {saved.length === 0 ? (
                <EmptyState
                  title="Nothing saved yet"
                  description="Generate recommendations and bookmark the options you want to revisit."
                  action={() => changePage("recommendations")}
                />
              ) : (
                <div className="cw-saved-list">
                  {saved.map((entry) => (
                    <article className="cw-panel cw-saved-item" key={entry.id}>
                      <div className="cw-provider-logo aws">☁</div>
                      <div className="cw-saved-info">
                        <h3>{entry.name}</h3>
                        <p>
                          Saved on {entry.date}
                          {entry.details?.monthly_cost != null
                            ? ` · ${formatUSD(entry.details.monthly_cost)}/mo`
                            : ""}
                          {entry.details?.score != null ? ` · Score ${entry.details.score}/100` : ""}
                        </p>
                        <p>
                          {entry.details?.service ||
                            entry.details?.description ||
                            "Cloud configuration"}
                        </p>
                      </div>

                      <div className="cw-history-actions">
                        <button
                          type="button"
                          className="cw-button cw-primary cw-btn-sm"
                          onClick={() => setSetupProvider(entry.details?.provider || entry.name)}
                        >
                          Setup →
                        </button>
                        <button
                          type="button"
                          className="cw-button cw-outline cw-btn-sm"
                          onClick={async () => {
                            try {
                              await deleteSavedRecommendationApi(entry.id);
                              setSaved((old) => old.filter((item) => item.id !== entry.id));
                              showToast(`Removed ${entry.name}`);
                            } catch (err) {
                              showToast(err?.message || "Failed to remove saved item.");
                            }
                          }}
                        >
                          Remove
                        </button>
                      </div>
                    </article>
                  ))}
                </div>
              )}

              <p className="cw-muted" style={{ marginTop: 14 }}>
                Saved recommendations are stored directly in your CloudWise database account.
              </p>
            </>
          )}

          {page === "settings" && (
            <>
              <PageHeading title="Settings" />

              <div className="cw-panel cw-form cw-settings">
                <SectionHeading title="Profile information" />

                <Field label="Full name">
                  <input value={user?.name || ""} readOnly />
                </Field>

                <Field label="Email address">
                  <input value={user?.email || ""} readOnly />
                </Field>

                <SectionHeading title="Display currency" />

                <Field
                  label={`Preferred currency (${fxSource === "live" ? "live daily FX rates" : "reference FX rates"})`}
                >
                  <select
                    value={currency}
                    onChange={(e) => handleCurrencyChange(e.target.value)}
                  >
                    {currencies.map((c) => (
                      <option key={c.code} value={c.code}>
                        {c.code} — {c.name} ({c.symbol}) · 1 USD = {c.symbol}
                        {c.rate_from_usd}
                      </option>
                    ))}
                  </select>
                </Field>

                <SectionHeading title="Appearance" />

                <div className="cw-appearance-row">
                  <div className="cw-appearance-info">
                    <span className="cw-appearance-icon" aria-hidden="true">
                      {theme === "dark" ? "☾" : "☀"}
                    </span>
                    <div className="cw-appearance-text">
                      <p>Dark mode</p>
                      <small>
                        {theme === "dark"
                          ? "On — dark theme enabled"
                          : "Off — light theme enabled"}
                      </small>
                    </div>
                  </div>

                  <div className="cw-appearance-control">
                    <span
                      className={`cw-mode-status ${theme === "dark" ? "is-on" : ""}`}
                    >
                      {theme === "dark" ? "On" : "Off"}
                    </span>
                    <button
                      type="button"
                      className={`cw-mode-switch ${theme === "dark" ? "is-dark" : ""}`}
                      onClick={() =>
                        handleThemeChange(theme === "dark" ? "light" : "dark")
                      }
                      role="switch"
                      aria-checked={theme === "dark"}
                      aria-label="Toggle dark mode"
                    >
                      <span className="cw-mode-knob" />
                    </button>
                  </div>
                </div>

                <SectionHeading title="Account" />

                <div className="cw-account-actions">
                  <button
                    type="button"
                    className="cw-button cw-outline"
                    onClick={onLogout}
                  >
                    Log out
                  </button>

                  {!deleteConfirmOpen && (
                    <button
                      type="button"
                      className="cw-button cw-outline"
                      onClick={() => {
                        setDeleteConfirmOpen(true);
                        setDeletePassword("");
                        setDeleteError("");
                      }}
                    >
                      Delete account
                    </button>
                  )}
                </div>

                {deleteConfirmOpen && (
                  <form
                    className="cw-delete-account-box"
                    onSubmit={async (e) => {
                      e.preventDefault();
                      if (!deletePassword.trim()) {
                        setDeleteError("Please enter your password to confirm.");
                        return;
                      }
                      setDeleteLoading(true);
                      setDeleteError("");
                      try {
                        await deleteAccount(deletePassword);
                        try {
                          localStorage.removeItem(savedStorageKey);
                          localStorage.removeItem(notificationStorageKey);
                          localStorage.removeItem(`cloudwiseWelcomeShown_${userKey}`);
                        } catch {
                          // Ignore storage cleanup errors
                        }
                        clearSession();
                        onLogout();
                      } catch (err) {
                        setDeleteError(
                          err?.message || "Failed to delete account. Please try again."
                        );
                        setDeleteLoading(false);
                      }
                    }}
                  >
                    <p className="cw-delete-account-note">
                      Enter your password to permanently delete your account and saved
                      recommendation history.
                    </p>

                    <Field label="Current password" error={deleteError}>
                      <input
                        type="password"
                        autoComplete="current-password"
                        placeholder="Enter your password"
                        value={deletePassword}
                        disabled={deleteLoading}
                        onChange={(e) => {
                          setDeletePassword(e.target.value);
                          if (deleteError) setDeleteError("");
                        }}
                      />
                    </Field>

                    <div className="cw-account-actions">
                      <button
                        type="submit"
                        className="cw-button cw-primary"
                        disabled={deleteLoading}
                      >
                        {deleteLoading ? "Deleting..." : "Confirm delete"}
                      </button>
                      <button
                        type="button"
                        className="cw-button cw-outline"
                        disabled={deleteLoading}
                        onClick={() => {
                          setDeleteConfirmOpen(false);
                          setDeletePassword("");
                          setDeleteError("");
                        }}
                      >
                        Cancel
                      </button>
                    </div>
                  </form>
                )}
              </div>
            </>
          )}
        </main>

        <footer className="cw-footer">
          <span>© 2026 CloudWise</span>
          <span>Cloud planning, made simpler.</span>
        </footer>
      </div>

      {toast && (
        <div className="cw-toast" role="status" aria-live="polite">
          {toast}
        </div>
      )}
    </div>
  );
}
