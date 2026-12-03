import { describe, it, expect } from "vitest";
import { encodeShare, decodeShare, buildShareUrl } from "./shareLink.js";

describe("utils/shareLink", () => {
  it("round-trips a recommendation request including weights", () => {
    const payload = {
      workload: "Machine Learning",
      budget: 500,
      cpu: 4,
      ram: 16,
      storage: 250,
      traffic: "High",
      priority: "Performance",
      region: "India",
      commitment: "1-year",
      growth_rate_percent: 5,
      weights: {
        budget: 25,
        workload: 35,
        scalability: 15,
        reliability: 15,
        priority: 10,
      },
    };

    const encoded = encodeShare(payload);
    expect(encoded).not.toMatch(/[+/=]/); // URL-safe base64url

    const decoded = decodeShare(encoded);
    expect(decoded).toEqual(payload);
  });

  it("returns null for invalid or malformed share tokens", () => {
    expect(decodeShare("")).toBeNull();
    expect(decodeShare(null)).toBeNull();
    expect(decodeShare("!!!not-valid-base64!!!")).toBeNull();
    // Valid base64url JSON but missing required workload string
    const withoutWorkload = encodeShare({ budget: 100 });
    expect(decodeShare(withoutWorkload)).toBeNull();
  });

  it("builds a /dashboard?share=... URL", () => {
    const url = buildShareUrl(
      { workload: "Web Application", budget: 100, cpu: 2, ram: 4, storage: 50 },
      "https://cloudwise.example"
    );
    expect(url.startsWith("https://cloudwise.example/dashboard?share=")).toBe(true);
    const token = new URL(url).searchParams.get("share");
    expect(decodeShare(token)).toMatchObject({
      workload: "Web Application",
      budget: 100,
    });
  });
});
