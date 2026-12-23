/** Shows **bold**, "- " lists and "1. " lists. Everything else stays plain text, so an answer can never add HTML. */
export default function ChatText({ text }) {
  const blocks = [];
  for (const raw of text.split('\n')) {
    const line = raw.trim();
    const item = line.match(/^(?:([-*•])|(\d+)[.)])\s+(.*)/);
    const kind = !item ? 'p' : item[1] ? 'ul' : 'ol';
    const last = blocks.at(-1);
    if (!line) blocks.push(null);
    else if (item && last?.kind === kind) last.lines.push(item[3]);
    else if (!item && last?.kind === 'p') last.lines.push(line);
    else blocks.push({ kind, lines: [item ? item[3] : line], start: item?.[2] });
  }
  return blocks.filter(Boolean).map((block, i) => {
    if (block.kind === 'p') return <p key={i}>{block.lines.map((l, n) => <span key={n}>{n > 0 && <br />}{bold(l)}</span>)}</p>;
    const List = block.kind;
    return (
      <List key={i} start={block.start ? Number(block.start) : undefined}>
        {block.lines.map((l, n) => <li key={n}>{bold(l)}</li>)}
      </List>
    );
  });
}

/** Every second part of the split was between two pairs of stars. */
const bold = (line) => line.split(/\*\*(.+?)\*\*/g).map((part, i) => (i % 2 ? <strong key={i}>{part}</strong> : part));
