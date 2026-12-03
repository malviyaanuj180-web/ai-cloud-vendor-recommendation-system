import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import {
  ApiError,
  LOGOUT_EVENT,
  TOKEN_KEY,
  USER_KEY,
  getHistory,
  recommend,
  register,
  saveSession,
  clearSession,
} from "./client.js";

function mockResponse({ status = 200, ok = status >= 200 && status < 300, body = "" }) {
  const text = typeof body === "string" ? body : JSON.stringify(body);
  return {
    status,
    ok,
    text: vi.fn().mockResolvedValue(text),
  };
}

describe("api/client", () => {
  beforeEach(() => {
    clearSession();
    vi.stubGlobal("fetch", vi.fn());
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    clearSession();
  });

  it("attaches Authorization Bearer header when token is stored", async () => {
    saveSession("jwt-secret-123", { id: 1, name: "Asha", email: "asha@example.com" });
    fetch.mockResolvedValueOnce(mockResponse({ status: 200, body: [] }));

    await getHistory();

    expect(fetch).toHaveBeenCalledTimes(1);
    const [url, init] = fetch.mock.calls[0];
    expect(url).toMatch(/\/api\/history$/);
    expect(init.headers.Authorization).toBe("Bearer jwt-secret-123");
  });

  it("parses backend error shape into ApiError with status and fieldErrors", async () => {
    fetch.mockResolvedValueOnce(
      mockResponse({
        status: 400,
        body: {
          status: 400,
          error: "Bad Request",
          message: "Validation failed",
          errors: { email: "must be a valid email", password: "min 8 chars" },
        },
      })
    );

    let caught = null;
    try {
      await register({ name: "Asha", email: "bad", password: "123" });
    } catch (err) {
      caught = err;
    }

    expect(caught).toBeInstanceOf(ApiError);
    expect(caught.status).toBe(400);
    expect(caught.message).toBe("Validation failed");
    expect(caught.fieldErrors).toEqual({
      email: "must be a valid email",
      password: "min 8 chars",
    });
  });

  it("clears session and dispatches cloudwise:logout on 401 for authed call", async () => {
    saveSession("expired-token", { id: 1, name: "Asha", email: "asha@example.com" });
    const logoutHandler = vi.fn();
    window.addEventListener(LOGOUT_EVENT, logoutHandler);

    fetch.mockResolvedValueOnce(
      mockResponse({
        status: 401,
        body: { status: 401, message: "Token expired" },
      })
    );

    await expect(getHistory()).rejects.toMatchObject({
      status: 401,
      message: "Token expired",
    });

    expect(localStorage.getItem(TOKEN_KEY)).toBeNull();
    expect(localStorage.getItem(USER_KEY)).toBeNull();
    expect(logoutHandler).toHaveBeenCalledTimes(1);

    window.removeEventListener(LOGOUT_EVENT, logoutHandler);
  });

  it("retries optional-auth public calls anonymously after 401", async () => {
    saveSession("stale-token", { id: 1, name: "Asha", email: "asha@example.com" });
    const logoutHandler = vi.fn();
    window.addEventListener(LOGOUT_EVENT, logoutHandler);

    fetch
      .mockResolvedValueOnce(mockResponse({ status: 401, body: { message: "Expired" } }))
      .mockResolvedValueOnce(mockResponse({ status: 200, body: { results: [{ id: "aws" }] } }));

    const result = await recommend({ workload: "Web Application", budget: 100 });

    expect(result).toEqual({ results: [{ id: "aws" }] });
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(fetch.mock.calls[0][1].headers.Authorization).toBe("Bearer stale-token");
    expect(fetch.mock.calls[1][1].headers.Authorization).toBeUndefined();
    expect(logoutHandler).toHaveBeenCalledTimes(1);

    window.removeEventListener(LOGOUT_EVENT, logoutHandler);
  });
});
