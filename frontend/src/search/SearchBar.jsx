import React, { useState, useEffect, memo } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { fetchSongs, songsUrl, MIN_QUERY_LENGTH } from './searchSlice';
import { setTrack,togglePlay } from '../music-player/playerSlice';
import Highlight from '../utils/Highlight';
import { containsTerm } from '../utils/containsTerm';
import AlbumCover from '../album-cover/AlbumCover';

const SUGGESTION_COUNT = 4;


const SearchCard = memo(({ item, isPlaying, isCurrent }) => {
  const dispatch = useDispatch();

  const isPlayable = item?.fileThere;

  const handleCardClick = () => {
    if (!isPlayable) return;
    dispatch(setTrack(item));
  };

  const handlePlayPause = (e) => {
    e.stopPropagation();

    if (!isPlayable) return;

    if (isCurrent) {
      dispatch(togglePlay());
    } else {
      dispatch(setTrack(item));
    }
  };

  return (
    <div
      className={`card card-animate ${!isPlayable ? 'disabled' : ''}`}
      onClick={handleCardClick}
      aria-disabled={!isPlayable}
      title={isPlayable ? undefined : 'No audio file for this song yet'}
    >

      <div className="album-placeholder has-cover">
        <AlbumCover artist={item.artist} album={item.album} />

        {isPlayable && (
          <div className="overlay">
            <button className="play-btn" onClick={handlePlayPause}>
              {isCurrent && isPlaying ? (
                // ⏸
                <svg width="32" height="32" viewBox="0 0 24 24" fill="black">
                  <path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/>
                </svg>
              ) : (
                // ▶
                <svg width="32" height="32" viewBox="0 0 24 24" fill="black">
                  <path d="M8 5v14l11-7z"/>
                </svg>
              )}
            </button>
          </div>
        )}
      </div>

      <div className="card-content-wrapper">
        <h2 className="album-title">{item.album}</h2>
        <div className="card-subtitle-row">
          <span className="artist-name">{item.title}</span>
          <span className="genre-tag">{item.genre}</span>        </div>
      </div>
    </div>
  );
});

// Set display name for better debugging in Profiler
SearchCard.displayName = 'SearchCard';

const SearchBar = () => {
  const dispatch = useDispatch();
  const [isFocused, setIsFocused] = useState(false);
  const [query, setQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  // Top hits shown under the input while typing: { term, items, hasMore }
  const [suggestions, setSuggestions] = useState({ term: '', items: [], hasMore: false });

  const { term, page, cursors, results, hasNext, nextCursor, status, error } =
    useSelector((state) => state.search);
  const { currentTrack, isPlaying } = useSelector(state => state.player);
  const isLoading = status === 'loading';

  // First page of the catalogue on load
  useEffect(() => {
    dispatch(fetchSongs({ term: '', page: 0 }));
  }, [dispatch]);

  useEffect(() => {
    const handler = setTimeout(() => {
      setDebouncedQuery(query.trim());
    }, 250);
    return () => clearTimeout(handler);
  }, [query]);

  // Ask the backend for the top few matches as the user types
  useEffect(() => {
    if (debouncedQuery.length < MIN_QUERY_LENGTH) return;

    const controller = new AbortController();
    fetch(songsUrl(debouncedQuery, null, SUGGESTION_COUNT), { signal: controller.signal })
      .then((res) => res.json())
      .then((json) => {
        if (json.success) {
          setSuggestions({ term: debouncedQuery, items: json.data, hasMore: json.hasNext });
        }
      })
      .catch((err) => {
        if (err.name !== 'AbortError') console.error('Error fetching suggestions:', err);
      });
    // A newer keystroke cancels the request still in flight
    return () => controller.abort();
  }, [debouncedQuery]);

  const queryIsLongEnough = query.trim().length >= MIN_QUERY_LENGTH;
  // Only show suggestions that belong to what's in the box right now
  const currentSuggestions =
    suggestions.term === debouncedQuery && debouncedQuery === query.trim() ? suggestions : null;

  const handleFinalSearch = (searchTerm) => {
    const cleanTerm = searchTerm.trim();
    if (cleanTerm.length < MIN_QUERY_LENGTH) return;
    setIsFocused(false);
    dispatch(fetchSongs({ term: cleanTerm, page: 0 }));
  };

  const handleClearSearch = () => {
    setQuery('');
    dispatch(fetchSongs({ term: '', page: 0 }));
  };

  // Next follows the cursor the backend just returned; Prev and Retry reuse a remembered one
  const goToPage = (newPage) => {
    const cursor = newPage === page + 1 ? nextCursor : cursors[newPage] ?? null;
    dispatch(fetchSongs({ term, page: newPage, cursor }));
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  return (
    <div className="container">
      <header className="app-header">
        <h1 className="title">
          <a href="/" style={{ textDecoration: 'none', color: 'inherit' }}>
            Beatbound
          </a>
        </h1>
        <p className="subtitle">Where every beat tells a story</p>
      </header>
      <div className="search-wrapper">
        <input
          type="text"
          className="search-input"
          placeholder="Search artists, albums, or songs..."
          value={query}
          onFocus={() => setIsFocused(true)}
          onBlur={() => setTimeout(() => setIsFocused(false), 500)}
          onKeyDown={(e) => e.key === 'Enter' && handleFinalSearch(query)}
          onChange={(e) => setQuery(e.target.value)}
        />
        <button
          className="search-submit-btn"
          onClick={() => handleFinalSearch(query)}
          aria-label="Submit search"
        >
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <circle cx="11" cy="11" r="8"></circle>
            <line x1="21" y1="21" x2="16.65" y2="16.65"></line>
          </svg>
        </button>

        {/* Search Container: shows the top hits from the backend as the user types */}
        {isFocused && query.trim().length > 0 && (
          <div className="search-suggestions-container" >
            {!queryIsLongEnough ? (
              <p className="no-results">Type at least {MIN_QUERY_LENGTH} characters</p>
            ) : !currentSuggestions ? (
              <p className="no-results">Searching...</p>
            ) : currentSuggestions.items.length > 0 ? (
              <>
                <div className="mini-results-grid">
                  {currentSuggestions.items.map((hit) => (
                    <div
                      key={hit.id}
                      className="mini-result-item"
                      // Search for what was typed, not the hit's title: the search bar keeps the
                      // user's term and the results page shows every match for it
                      onMouseDown={() => handleFinalSearch(query)}
                    >
                      <div className="mini-art">
                        <AlbumCover artist={hit.artist} album={hit.album} />
                      </div>
                      <div className="mini-text">
                        <span className="mini-title"><Highlight text={hit.title} term={currentSuggestions.term} /></span>
                        <span className="mini-subtitle">
                          {/* Show the album when the match is there, since the dropdown otherwise only has title and artist */}
                          {containsTerm(hit.album, currentSuggestions.term) &&
                           !containsTerm(hit.title, currentSuggestions.term) &&
                           !containsTerm(hit.artist, currentSuggestions.term) ? (
                            <>{hit.artist} · <Highlight text={hit.album} term={currentSuggestions.term} /></>
                          ) : (
                            <Highlight text={hit.artist} term={currentSuggestions.term} />
                          )}
                        </span>
                      </div>
                    </div>
                  ))}
                </div>

                <button
                  className="see-all-results"
                  onMouseDown={() => handleFinalSearch(query)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') {
                      handleFinalSearch(query);
                    }
                  }}
                >
                  {currentSuggestions.hasMore ? 'See all results' : 'Show these results'}
                </button>
              </>
            ) : (
              <p className="no-results">No matches found</p>
            )}
          </div>
        )}
      </div>

      <div className="results-status">
        {isLoading ? (
          <h2 className="results-title">&nbsp;</h2>
        ) : term ? (
          <h2 className="results-title">Results for "{term}"</h2>
        ) : (
          <h2 className="results-title">All Albums</h2>
        )}
      </div>

      <div className="results-container">
        {isLoading ? (
          <div className="loader-container">
            <div className="spinner"></div>
            <p className="loading-text">Finding your rhythm...</p>
          </div>
        ) : status === 'failed' ? (
          <div className="no-results-state">
            <p>Couldn't load songs: {error}</p>
            <button onClick={() => goToPage(page)}>Try again</button>
          </div>
        ) : (
          <div className="results-grid">
            {results.length > 0 ? (
              results.map((item) => (
              <SearchCard
                  key={item.id}
                  item={item}
                  isPlaying={isPlaying}
                  isCurrent={currentTrack?.id === item.id}
                />
              ))
            ) : term ? (
              <div className="no-results-state">
                <p>No albums found for "{term}"</p>
                <button onClick={handleClearSearch}>Clear Search</button>
              </div>
            ) : (
              <div className="no-results-state">
                <p>No songs yet</p>
              </div>
            )}
          </div>
        )}
      </div>

      {(page > 0 || hasNext) && (
        <div className="pagination">
          <button
            className="pagination-btn"
            disabled={page === 0 || isLoading}
            onClick={() => goToPage(page - 1)}
          >
            ← Prev
          </button>

          {/* The backend has no total count, so there's no "of N" */}
          <span className="page-info">
            Page {page + 1}
          </span>

          <button
            className="pagination-btn"
            disabled={!hasNext || isLoading}
            onClick={() => goToPage(page + 1)}
          >
            Next →
          </button>
        </div>
      )}
    </div>
  );
};

export default SearchBar;
