import React, { useState, useEffect, useRef} from 'react';
import { useSelector,useDispatch } from 'react-redux';
import { togglePlay } from './playerSlice';
import { createLogger } from '../utils/logger';
import AlbumCover from '../album-cover/AlbumCover';

const log = createLogger('MusicPlayer');

/** When a presigned S3 link stops working, read from its own query string (null if not an S3 link). */
function linkExpiresAt(url) {
  try {
    const params = new URL(url).searchParams;
    const signedAt = params.get('X-Amz-Date'); // e.g. 20261124T091656Z
    const seconds = Number(params.get('X-Amz-Expires'));
    if (!signedAt || !seconds) return null;
    const [, y, mo, d, h, mi, s] = signedAt.match(/^(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})Z$/) ?? [];
    if (!y) return null;
    return Date.UTC(y, mo - 1, d, h, mi, s) + seconds * 1000;
  } catch {
    return null;
  }
}

/**
 * Asks the backend how to play a song.
 * - S3 mode: the backend answers { url } (a presigned link) -> { src: url, remote: true }
 * - local mode: the backend streams the MP3 itself         -> { src: endpoint, remote: false }
 * Returns null if the request failed; the failure is logged here.
 */
async function fetchStreamSource(trackId) {
  const endpoint = `api/music/stream/${trackId}`;
  let res;
  try {
    res = await fetch(endpoint);
  } catch (err) {
    log.error('Stream request failed: backend unreachable', { trackId, error: err.message });
    return null;
  }

  if (!res.ok) {
    // The backend's errors are { success: false, error: "..." }; a proxy error may not be JSON
    const body = await res.json().catch(() => null);
    log.error('Stream request failed', {
      trackId,
      status: res.status,
      error: body?.error ?? res.statusText,
    });
    return null;
  }

  if (!res.headers.get('content-type')?.includes('application/json')) {
    // Local mode: this response is the MP3 itself. Stop downloading it here; the <audio>
    // element requests it again with Range headers so it can seek.
    res.body?.cancel();
    return { src: endpoint, remote: false };
  }

  const data = await res.json().catch(() => null);
  if (!data?.url) {
    log.error('Stream response had no url', { trackId, body: data });
    return null;
  }
  return { src: data.url, remote: true };
}

const MusicPlayer = () => {
  const dispatch = useDispatch();
  // Dummy data: 180 seconds = 3 minutes
//   const duration = 180; 
  const { currentTrack, isPlaying } = useSelector((state) => state.player);

  const [currentTime, setCurrentTime] = useState(0);
  // const [isPaused, setIsPaused] = useState(true);
  const [duration, setDuration] = useState(0);

  const audioRef = useRef(null);
  // Read by the <audio> event handlers, which are attached once and would otherwise see stale props
  const trackRef = useRef(null);       // the song that should be playing
  const sourceRef = useRef(null);      // { src, remote } it is playing from
  const isPlayingRef = useRef(false);
  const positionRef = useRef(0);       // last known position, to resume after a link refresh
  const refreshedRef = useRef(false);  // already fetched a fresh link for the current failure

  useEffect(() => {
    isPlayingRef.current = isPlaying;
  }, [isPlaying]);

  useEffect(() => {
    // initialize audio only once
    audioRef.current = new Audio();

    const audio = audioRef.current;

    // event Listeners for the Stream
    const onLoadedMetadata = () => setDuration(audio.duration);
    const onTimeUpdate = () => {
      positionRef.current = audio.currentTime;
      setCurrentTime(audio.currentTime);
    };
    // const onEnded = () => setIsPaused(true);
    const onEnded = () => dispatch(togglePlay());
    // The current link loaded fine, so a later failure may refresh it again
    const onCanPlay = () => { refreshedRef.current = false; };

    /*
     * The browser fetches the audio itself (from S3 in S3 mode), so a failing link surfaces here,
     * not in playSong. The usual S3 cause is an expired presigned link: the user paused for longer
     * than its lifetime (1h), then resumed or seeked. Get a fresh link once and carry on from the
     * same position; if the fresh link fails too, the problem is something else (missing file,
     * bad credentials), so log it and stop.
     */
    const onError = async () => {
      const track = trackRef.current;
      const source = sourceRef.current;
      if (!track || !source) return;

      const failure = {
        trackId: track.id,
        mediaError: audio.error?.code, // 2 = network (403/404 from S3), 4 = not playable
        position: positionRef.current,
      };
      if (!source.remote) {
        log.error('Playback failed', failure);
        return;
      }
      const expiresAt = linkExpiresAt(source.src);
      failure.linkExpired = expiresAt == null ? 'unknown' : Date.now() >= expiresAt;
      if (refreshedRef.current) {
        log.error('Playback failed with a fresh link too; giving up', failure);
        return;
      }

      refreshedRef.current = true;
      log.warn('Stream link failed, fetching a fresh one', failure);
      const fresh = await fetchStreamSource(track.id);
      if (!fresh || trackRef.current !== track) return; // already logged, or the user moved on

      const resumeAt = positionRef.current;
      sourceRef.current = fresh;
      audio.src = fresh.src;
      audio.addEventListener('loadedmetadata', () => { audio.currentTime = resumeAt; }, { once: true });
      if (isPlayingRef.current) {
        audio.play().catch((err) => log.error('Could not resume after refreshing the link', {
          trackId: track.id, error: err.name,
        }));
      }
      log.info('Resumed with a fresh stream link', { trackId: track.id, position: resumeAt });
    };

    audio.addEventListener('loadedmetadata', onLoadedMetadata);
    audio.addEventListener('timeupdate', onTimeUpdate);
    audio.addEventListener('ended', onEnded);
    audio.addEventListener('canplay', onCanPlay);
    audio.addEventListener('error', onError);

    return () => {
      audio.pause();
      audio.removeEventListener('loadedmetadata', onLoadedMetadata);
      audio.removeEventListener('timeupdate', onTimeUpdate);
      audio.removeEventListener('ended', onEnded);
      audio.removeEventListener('canplay', onCanPlay);
      audio.removeEventListener('error', onError);
    };
  }, [dispatch]);


  useEffect(() => {
    trackRef.current = currentTrack;
    sourceRef.current = null;
    refreshedRef.current = false;
    positionRef.current = 0;
    if (!currentTrack) return;

    const audio = audioRef.current;

    if (currentTrack.fileThere === false) {
      // The cards don't offer these, but don't ask the backend for a link to a file that isn't there
      log.warn('Song has no audio file; not requesting a stream', { trackId: currentTrack.id });
      return;
    }

    const playSong = async () => {
      audio.pause(); // stop previous
      audio.currentTime = 0;

      const source = await fetchStreamSource(currentTrack.id);
      // null: the failure is already logged. A different track: the user clicked another song
      // while this request was in flight, so don't overwrite it.
      if (!source || trackRef.current !== currentTrack) return;

      sourceRef.current = source;
      audio.src = source.src;
      try {
        await audio.play();
      } catch (err) {
        // AbortError: interrupted by the next song's src change, which is expected
        if (err.name === 'AbortError') {
          log.debug('Play interrupted by a new source', { trackId: currentTrack.id });
        } else {
          log.error('Could not start playback', { trackId: currentTrack.id, error: err.name });
        }
      }
    };

    playSong();

    return () => {
      audio.pause();
    };

  }, [currentTrack]);

  useEffect(() => {
    const audio = audioRef.current;
    if (!audio || !audio.src) return;

    if (isPlaying) {
      // A rejected resume (e.g. an expired link) also fires 'error', which onError handles
      audio.play().catch((err) => log.debug('Resume did not start', { error: err.name }));
    } else {
      audio.pause();
    }
  }, [isPlaying]);

  // Scrubbing the slider
  const handleSliderChange = (e) => {
    const time = Number(e.target.value);
    audioRef.current.currentTime = time; 
    setCurrentTime(time);
  };

//   const progressPercent = (currentTime / duration) * 100;
  const progressPercent = duration ? (currentTime / duration) * 100 : 0;

  const formatTime = (seconds) => {
    const mins = Math.floor(seconds / 60);
    const secs = Math.floor(seconds % 60);
    return `${mins}:${secs < 10 ? '0' : ''}${secs}`;
  };

    return (
        <div className="player-wrapper">
            <div className="player-pill">
            <div className="player-info">
                {currentTrack && (
                  <div className="player-cover">
                    <AlbumCover artist={currentTrack.artist} album={currentTrack.album} />
                  </div>
                )}
                <div className="player-text">
                  <p className="player-album-name">
                    {currentTrack?.title || "No song"}
                  </p>
                  <p className="player-artist-name">
                    {currentTrack?.artist || ""}
                  </p>
                </div>
            </div>

            <div className="progress-container">
                <span className="time-text">{formatTime(currentTime)}</span>
                <input
                type="range"
                min="0"
                max={duration || 0}
                value={currentTime}
                onChange={handleSliderChange}
                className="progress-slider"
                style={{ '--progress': `${progressPercent}%` }}
                />
                <span className="time-text">{formatTime(duration)}</span>
            </div>

            {/* main Controls section */}
            <div className="controls-row">
                <button className="nav-btn">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M6 6h2v12H6zm3.5 6l8.5 6V6z"/></svg>
                </button>
            
                <button className="play-pause-btn" onClick={() => dispatch(togglePlay())}>
                    {!isPlaying ? (
                    <svg width="32" height="32" viewBox="0 0 24 24" fill="black"><path d="M8 5v14l11-7z"/></svg>
                    ) : (
                    <svg width="32" height="32" viewBox="0 0 24 24" fill="black"><path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/></svg>
                    )}
                </button>

                <button className="nav-btn">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg>
                </button>
            </div>
        </div>
    </div>
  );
};

export default MusicPlayer;
