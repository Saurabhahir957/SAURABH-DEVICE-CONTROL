import { useEffect, useState, useCallback } from 'react'; import { api } from './api.js';
// Loads from the API and re-polls (default 10 s) so online/session state stays live.
export function useApi(path, every = 10000) {
  const [data, setData] = useState(null), [error, setError] = useState('');
  const load = useCallback(() => api(path).then(d => { setData(d); setError(''); }).catch(e => setError(e.message)), [path]);
  useEffect(() => { load(); if (!every) return; const t = setInterval(load, every); return () => clearInterval(t); }, [load, every]);
  return { data, error, reload: load };
}
