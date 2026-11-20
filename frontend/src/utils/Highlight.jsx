const escapeRegExp = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

/** Renders text with every case-insensitive occurrence of term wrapped in <mark>. */
const Highlight = ({ text, term }) => {
  if (!text || !term) return text ?? null;

  // A capturing group keeps the matched parts in the split result, at the odd indexes
  const parts = text.split(new RegExp(`(${escapeRegExp(term)})`, 'gi'));
  return parts.map((part, i) =>
    i % 2 === 1 ? <mark key={i} className="match">{part}</mark> : part
  );
};

export default Highlight;
