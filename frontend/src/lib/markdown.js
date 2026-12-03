// Tiny, safe markdown parser (no HTML injection): paragraphs, headings,
// bullet / numbered lists, **bold**, *italic* and `code`.

/** Split inline text into tokens: {type: "text"|"strong"|"em"|"code", value} */
export function parseInline(text) {
  const tokens = [];
  const pattern = /(\*\*([^*]+)\*\*|__([^_]+)__|`([^`]+)`|\*([^*\s][^*]*)\*)/g;
  let lastIndex = 0;
  let match;

  while ((match = pattern.exec(text)) !== null) {
    if (match.index > lastIndex) {
      tokens.push({ type: "text", value: text.slice(lastIndex, match.index) });
    }
    if (match[2] !== undefined || match[3] !== undefined) {
      tokens.push({ type: "strong", value: match[2] ?? match[3] });
    } else if (match[4] !== undefined) {
      tokens.push({ type: "code", value: match[4] });
    } else {
      tokens.push({ type: "em", value: match[5] });
    }
    lastIndex = pattern.lastIndex;
  }

  if (lastIndex < text.length) tokens.push({ type: "text", value: text.slice(lastIndex) });
  return tokens;
}

/**
 * Parse markdown into blocks:
 *  {type:"p", inline}, {type:"h", level, inline}, {type:"ul"|"ol", items:[inline]}
 */
export function parseMarkdown(markdown) {
  const lines = String(markdown || "").replace(/\r\n?/g, "\n").split("\n");
  const blocks = [];
  let paragraph = [];
  let list = null;

  const flushParagraph = () => {
    if (paragraph.length) {
      blocks.push({ type: "p", inline: parseInline(paragraph.join(" ")) });
      paragraph = [];
    }
  };
  const flushList = () => {
    if (list) {
      blocks.push({ type: list.type, items: list.raw.map(parseInline) });
      list = null;
    }
  };

  lines.forEach((rawLine) => {
    const line = rawLine.trim();

    if (!line) {
      flushParagraph();
      flushList();
      return;
    }

    const heading = line.match(/^(#{1,6})\s+(.*)$/);
    if (heading) {
      flushParagraph();
      flushList();
      blocks.push({ type: "h", level: heading[1].length, inline: parseInline(heading[2]) });
      return;
    }

    const bullet = line.match(/^[-*•]\s+(.*)$/);
    const numbered = line.match(/^\d+[.)]\s+(.*)$/);
    if (bullet || numbered) {
      flushParagraph();
      const type = bullet ? "ul" : "ol";
      if (!list || list.type !== type) {
        flushList();
        list = { type, raw: [] };
      }
      list.raw.push((bullet || numbered)[1]);
      return;
    }

    if (list) {
      // indented line = continuation of the previous list item
      if (/^\s{2,}/.test(rawLine) && list.raw.length) {
        list.raw[list.raw.length - 1] += ` ${line}`;
        return;
      }
      flushList();
    }

    paragraph.push(line);
  });

  flushParagraph();
  flushList();
  return blocks;
}
