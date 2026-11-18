-- Paging the catalogue is "ORDER BY sort_order LIMIT n OFFSET m". Without an index Postgres has to
-- read and sort the whole table for every page; with it, it walks the index and stops after n rows.

CREATE INDEX idx_songs_sort_order ON songs (sort_order);
