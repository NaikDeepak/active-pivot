import { useEffect, useState } from 'react';

/** Loads the flat, raw EOD records for the trade-level browser view. */
export function useRecords(active) {
  const [records, setRecords] = useState([]);
  const [loaded, setLoaded] = useState(false);

  useEffect(() => {
    if (!active || loaded) return;
    fetch('/api/records')
      .then((res) => {
        if (!res.ok) throw new Error(`GET /api/records: ${res.status}`);
        return res.json();
      })
      .then((data) => {
        setRecords(data);
        setLoaded(true);
      })
      .catch((err) => console.error('[risk-ui] records load failed', err));
  }, [active, loaded]);

  return records;
}
