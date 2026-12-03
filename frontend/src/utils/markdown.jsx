// Tiny, safe markdown renderer (no raw HTML injection).
// Supports paragraphs, headings, **bold**, *italic*, `code`, bullet and numbered lists.
import { parseMarkdown } from "../lib/markdown.js";

function Inline({ tokens }) {
  return tokens.map((token, index) => {
    if (token.type === "strong") return <strong key={index}>{token.value}</strong>;
    if (token.type === "em") return <em key={index}>{token.value}</em>;
    if (token.type === "code") return <code key={index}>{token.value}</code>;
    return <span key={index}>{token.value}</span>;
  });
}

export function Markdown({ text, className = "" }) {
  const blocks = parseMarkdown(text);

  return (
    <div className={`cw-markdown ${className}`.trim()}>
      {blocks.map((block, index) => {
        if (block.type === "h") {
          const Tag = block.level <= 2 ? "h3" : "h4";
          return (
            <Tag key={index}>
              <Inline tokens={block.inline} />
            </Tag>
          );
        }
        if (block.type === "ul" || block.type === "ol") {
          const List = block.type;
          return (
            <List key={index}>
              {block.items.map((item, itemIndex) => (
                <li key={itemIndex}>
                  <Inline tokens={item} />
                </li>
              ))}
            </List>
          );
        }
        return (
          <p key={index}>
            <Inline tokens={block.inline} />
          </p>
        );
      })}
    </div>
  );
}

export default Markdown;
