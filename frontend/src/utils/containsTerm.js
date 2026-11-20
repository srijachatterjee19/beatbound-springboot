/** True when text contains term, ignoring case (the same rule as the backend's ILIKE search). */
export const containsTerm = (text, term) =>
  Boolean(text && term && text.toLowerCase().includes(term.toLowerCase()));
