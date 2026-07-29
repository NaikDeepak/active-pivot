import { useState, useEffect } from 'react';

const LABELS = {
  BOOK: 'Book',
  DESK: 'Desk',
  CURRENCY: 'Currency',
  RISK_FACTOR: 'Risk Factor',
  TENOR: 'Tenor',
};

const label = (dim) => LABELS[dim] ?? dim;

/**
 * Rows panel: pick which dimensions form the grid's row grouping, and their
 * order. Mirrors the ActivePivot "Rows" box — an ordered list you build up,
 * not a full drag-and-drop pivot builder.
 */
export default function DimensionPicker({ available, hierarchy, onApply, applying }) {
  const [selected, setSelected] = useState(hierarchy);

  useEffect(() => setSelected(hierarchy), [hierarchy]);

  const unselected = available.filter((d) => !selected.includes(d));
  const dirty = selected.length > 0 && JSON.stringify(selected) !== JSON.stringify(hierarchy);

  const move = (index, delta) => {
    const next = [...selected];
    const [item] = next.splice(index, 1);
    next.splice(index + delta, 0, item);
    setSelected(next);
  };

  const remove = (index) => setSelected(selected.filter((_, i) => i !== index));

  const add = (dim) => {
    if (!dim) return;
    setSelected([...selected, dim]);
  };

  return (
    <div className="panel rows-panel">
      <div className="panel-title">Rows</div>
      <ul className="rows-list">
        {selected.map((dim, i) => (
          <li key={dim} className="rows-item">
            <span className="rows-item-name">{label(dim)}</span>
            <span className="rows-item-controls">
              <button type="button" disabled={i === 0} onClick={() => move(i, -1)} aria-label="move up">
                ↑
              </button>
              <button
                type="button"
                disabled={i === selected.length - 1}
                onClick={() => move(i, 1)}
                aria-label="move down"
              >
                ↓
              </button>
              <button type="button" onClick={() => remove(i)} aria-label="remove">
                ✕
              </button>
            </span>
          </li>
        ))}
        {selected.length === 0 && <li className="rows-empty">Drop at least one dimension here</li>}
      </ul>
      {unselected.length > 0 && (
        <select className="rows-add" value="" onChange={(e) => add(e.target.value)}>
          <option value="" disabled>
            + Add dimension…
          </option>
          {unselected.map((dim) => (
            <option key={dim} value={dim}>
              {label(dim)}
            </option>
          ))}
        </select>
      )}
      <button
        type="button"
        className="rows-apply"
        disabled={!dirty || applying}
        onClick={() => onApply(selected)}
      >
        {applying ? 'Applying…' : 'Apply'}
      </button>
    </div>
  );
}

export { label as labelDimension };
