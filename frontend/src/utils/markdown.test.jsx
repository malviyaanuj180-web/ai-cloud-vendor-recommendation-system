import { describe, it, expect } from "vitest";
import { render, screen } from "@testing-library/react";
import { Markdown } from "./markdown.jsx";

describe("utils/markdown", () => {
  it("renders paragraphs, bold, italic, inline code, headings, and lists", () => {
    const md = [
      "## Architecture Overview",
      "",
      "Deploy on **Google Cloud** with *Vertex AI* and `Cloud Run`.",
      "",
      "- Low latency in **India**",
      "- Predictable monthly billing",
      "",
      "1. Provision VPC",
      "2. Deploy containers",
    ].join("\n");

    const { container } = render(<Markdown text={md} />);

    expect(screen.getByRole("heading", { level: 3, name: "Architecture Overview" })).toBeTruthy();
    expect(container.querySelector("strong")?.textContent).toBe("Google Cloud");
    expect(container.querySelector("em")?.textContent).toBe("Vertex AI");
    expect(container.querySelector("code")?.textContent).toBe("Cloud Run");
    expect(container.querySelectorAll("ul li")).toHaveLength(2);
    expect(container.querySelectorAll("ol li")).toHaveLength(2);
  });

  it("treats raw HTML as plain text without injecting scripts", () => {
    const { container } = render(<Markdown text='<script>alert("xss")</script> Safe text' />);
    expect(container.querySelector("script")).toBeNull();
    expect(container.textContent).toContain('<script>alert("xss")</script> Safe text');
  });
});
