import { useCallback, useEffect, useState } from 'react';
import { Client } from '@stomp/stompjs';

const keyOf = (path) => path.join('|');

// Flattens the REST snapshot tree into a key → node map.
// The REST root is named "TOTAL" but keyed by the empty path, matching push frames.
function flatten(dto, path, into) {
  const effectivePath = path === null ? [] : [...path, dto.name];
  into.set(keyOf(effectivePath), {
    key: keyOf(effectivePath),
    path: effectivePath,
    name: effectivePath.length === 0 ? 'TOTAL' : dto.name,
    level: effectivePath.length,
    riskMeasureSum: dto.riskMeasureSum,
    tradeCount: dto.tradeCount,
  });
  for (const child of dto.children) {
    flatten(child, effectivePath, into);
  }
  return into;
}

function comparePaths(a, b) {
  for (let i = 0; i < Math.min(a.length, b.length); i++) {
    const cmp = a[i].localeCompare(b[i]);
    if (cmp !== 0) return cmp;
  }
  return a.length - b.length;
}

/**
 * Holds the aggregate state: REST snapshot on mount, then per-cell patches
 * from the STOMP feed. Returns the root (grand total) plus DFS-ordered,
 * expansion-filtered rows for the grid, and lets the caller reconfigure the
 * row-grouping hierarchy (full server-side rebuild, so nodes are replaced
 * wholesale rather than patched).
 */
export function useAggregates() {
  const [nodes, setNodes] = useState(() => new Map());
  const [expanded, setExpanded] = useState(() => new Set(['']));
  const [connected, setConnected] = useState(false);
  const [hierarchy, setHierarchyState] = useState([]);
  const [reconfiguring, setReconfiguring] = useState(false);

  useEffect(() => {
    fetch('/api/aggregates')
      .then((res) => {
        if (!res.ok) throw new Error(`GET /api/aggregates: ${res.status}`);
        return res.json();
      })
      .then((root) => setNodes(flatten(root, null, new Map())))
      .catch((err) => console.error('[risk-ui] initial load failed', err));

    fetch('/api/aggregates/hierarchy')
      .then((res) => {
        if (!res.ok) throw new Error(`GET /api/aggregates/hierarchy: ${res.status}`);
        return res.json();
      })
      .then(setHierarchyState)
      .catch((err) => console.error('[risk-ui] hierarchy load failed', err));

    const client = new Client({
      brokerURL: `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}/ws`,
      reconnectDelay: 2000,
      onConnect: () => {
        setConnected(true);
        client.subscribe('/topic/aggregates', (frame) => {
          const cells = JSON.parse(frame.body);
          setNodes((prev) => {
            const next = new Map(prev);
            for (const cell of cells) {
              const key = keyOf(cell.path);
              next.set(key, {
                key,
                path: cell.path,
                name: cell.path.length === 0 ? 'TOTAL' : cell.path[cell.path.length - 1],
                level: cell.path.length,
                riskMeasureSum: cell.riskMeasureSum,
                tradeCount: cell.tradeCount,
              });
            }
            return next;
          });
        });
      },
      onDisconnect: () => setConnected(false),
      onWebSocketClose: () => setConnected(false),
    });
    client.activate();
    return () => client.deactivate();
  }, []);

  const toggleExpanded = useCallback((key) => {
    setExpanded((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  }, []);

  const setHierarchy = useCallback(async (dimensions) => {
    setReconfiguring(true);
    try {
      const res = await fetch('/api/aggregates/hierarchy', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ dimensions }),
      });
      if (!res.ok) throw new Error(`POST /api/aggregates/hierarchy: ${res.status}`);
      const root = await res.json();
      setNodes(flatten(root, null, new Map()));
      setExpanded(new Set(['']));
      setHierarchyState(dimensions);
      return true;
    } catch (err) {
      console.error('[risk-ui] hierarchy change failed', err);
      return false;
    } finally {
      setReconfiguring(false);
    }
  }, []);

  const all = [...nodes.values()].sort((a, b) => comparePaths(a.path, b.path));
  const childCounts = new Map();
  for (const node of all) {
    if (node.level > 0) {
      const parentKey = keyOf(node.path.slice(0, -1));
      childCounts.set(parentKey, (childCounts.get(parentKey) ?? 0) + 1);
    }
  }

  const isVisible = (node) => {
    for (let i = 0; i < node.path.length - 1; i++) {
      if (!expanded.has(keyOf(node.path.slice(0, i + 1)))) return false;
    }
    return true;
  };

  const rows = all
    .filter((n) => n.level > 0 && isVisible(n))
    .map((n) => ({
      ...n,
      hasChildren: (childCounts.get(n.key) ?? 0) > 0,
      expanded: expanded.has(n.key),
    }));

  return {
    root: nodes.get('') ?? null,
    rows,
    connected,
    toggleExpanded,
    hierarchy,
    setHierarchy,
    reconfiguring,
  };
}
