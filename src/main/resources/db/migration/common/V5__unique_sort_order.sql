-- Keyset pagination ("WHERE sort_order > :cursor ORDER BY sort_order LIMIT n") needs sort_order to
-- be unique: if two songs shared a value and a page ended between them, the next page would skip
-- the second one. Same index as V3, now also enforcing uniqueness.

DROP INDEX idx_songs_sort_order;
CREATE UNIQUE INDEX idx_songs_sort_order ON songs (sort_order);
