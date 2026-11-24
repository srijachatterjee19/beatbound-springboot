/**
 * A small console logger: every line carries a timestamp, level and module name, so player
 * errors are easy to find and filter in the browser console. Debug lines only show in dev builds.
 *
 *   const log = createLogger('MusicPlayer');
 *   log.error('Stream request failed', { trackId: '7', status: 404 });
 */
const LEVELS = { debug: 10, info: 20, warn: 30, error: 40 };
const MIN_LEVEL = import.meta.env.DEV ? LEVELS.debug : LEVELS.info;

export function createLogger(name) {
  const write = (level) => (message, context) => {
    if (LEVELS[level] < MIN_LEVEL) return;
    const line = `${new Date().toISOString()} ${level.toUpperCase()} [${name}] ${message}`;
    if (context === undefined) {
      console[level](line);
    } else {
      console[level](line, context);
    }
  };
  return {
    debug: write('debug'),
    info: write('info'),
    warn: write('warn'),
    error: write('error'),
  };
}
