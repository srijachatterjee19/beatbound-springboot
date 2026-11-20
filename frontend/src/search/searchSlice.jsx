import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';

export const PAGE_SIZE = 12;
// The backend rejects shorter queries (its trigram indexes need 3 characters)
export const MIN_QUERY_LENGTH = 3;

export const songsUrl = (term, page, size = PAGE_SIZE) =>
  term
    ? `api/music/songs/search?q=${encodeURIComponent(term)}&page=${page}&size=${size}`
    : `api/music/songs?page=${page}&size=${size}`;

/** Fetches one page from the backend: the catalogue when term is empty, otherwise search results. */
export const fetchSongs = createAsyncThunk(
  'search/fetchSongs',
  async ({ term = '', page = 0 }, { signal }) => {
    const res = await fetch(songsUrl(term, page), { signal });
    const json = await res.json().catch(() => null);
    if (!res.ok || !json?.success) {
      throw new Error(json?.error || `Request failed (${res.status})`);
    }
    return { items: json.data, hasNext: json.hasNext };
  }
);

const searchSlice = createSlice({
  name: 'search',
  initialState: {
    term: '',          // '' = browsing the catalogue
    page: 0,           // 0-based, as the backend counts
    results: [],       // songs on the current page
    hasNext: false,    // the backend has no total count, only whether another page exists
    status: 'idle',    // 'idle' | 'loading' | 'failed'
    error: null,
    requestId: null,   // latest request; responses from older ones are ignored
  },
  reducers: {},
  extraReducers: (builder) => {
    builder
      .addCase(fetchSongs.pending, (state, action) => {
        state.term = action.meta.arg.term ?? '';
        state.page = action.meta.arg.page ?? 0;
        state.status = 'loading';
        state.error = null;
        state.requestId = action.meta.requestId;
      })
      .addCase(fetchSongs.fulfilled, (state, action) => {
        if (action.meta.requestId !== state.requestId) return;
        state.results = action.payload.items;
        state.hasNext = action.payload.hasNext;
        state.status = 'idle';
      })
      .addCase(fetchSongs.rejected, (state, action) => {
        if (action.meta.requestId !== state.requestId) return;
        state.results = [];
        state.hasNext = false;
        state.status = 'failed';
        state.error = action.error.message;
      });
  },
});

export default searchSlice.reducer;
