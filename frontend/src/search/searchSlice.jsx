import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';

export const PAGE_SIZE = 12;
// The backend rejects shorter queries (its trigram indexes need 3 characters)
export const MIN_QUERY_LENGTH = 3;

/**
 * Keyset pagination: the first page has no cursor; every later page passes the nextCursor the
 * previous page returned. Each page then costs the backend the same, however deep it is.
 */
export const songsUrl = (term, cursor, size = PAGE_SIZE) => {
  const params = new URLSearchParams({ size });
  if (term) params.set('q', term);
  if (cursor) params.set('cursor', cursor);
  return `api/music/songs${term ? '/search' : ''}?${params}`;
};

/**
 * Fetches one page: the catalogue when term is empty, otherwise search results.
 * page is only the position shown to the user ("Page 3"); cursor is what the backend uses.
 */
export const fetchSongs = createAsyncThunk(
  'search/fetchSongs',
  async ({ term = '', cursor = null }, { signal }) => {
    const res = await fetch(songsUrl(term, cursor), { signal });
    const json = await res.json().catch(() => null);
    if (!res.ok || !json?.success) {
      throw new Error(json?.error || `Request failed (${res.status})`);
    }
    return { items: json.data, hasNext: json.hasNext, nextCursor: json.nextCursor ?? null };
  }
);

const searchSlice = createSlice({
  name: 'search',
  initialState: {
    term: '',          // '' = browsing the catalogue
    page: 0,           // 0-based position, for display and for Prev
    // cursors[i] = the cursor that loads page i (null for page 0). A cursor only leads forward,
    // so Prev goes back by reusing the one remembered for the previous page.
    cursors: [null],
    results: [],       // songs on the current page
    hasNext: false,    // the backend has no total count, only whether another page exists
    nextCursor: null,  // pass this to get the page after the current one
    status: 'idle',    // 'idle' | 'loading' | 'failed'
    error: null,
    requestId: null,   // latest request; responses from older ones are ignored
  },
  reducers: {},
  extraReducers: (builder) => {
    builder
      .addCase(fetchSongs.pending, (state, action) => {
        const { term = '', page = 0, cursor = null } = action.meta.arg;
        state.term = term;
        state.page = page;
        // Keep the cursors up to this page; anything after it belongs to a path we've left
        state.cursors = [...state.cursors.slice(0, page), cursor];
        state.status = 'loading';
        state.error = null;
        state.requestId = action.meta.requestId;
      })
      .addCase(fetchSongs.fulfilled, (state, action) => {
        if (action.meta.requestId !== state.requestId) return;
        state.results = action.payload.items;
        state.hasNext = action.payload.hasNext;
        state.nextCursor = action.payload.nextCursor;
        state.status = 'idle';
      })
      .addCase(fetchSongs.rejected, (state, action) => {
        if (action.meta.requestId !== state.requestId) return;
        state.results = [];
        state.hasNext = false;
        state.nextCursor = null;
        state.status = 'failed';
        state.error = action.error.message;
      });
  },
});

export default searchSlice.reducer;
