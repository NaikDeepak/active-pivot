import { useCallback, useEffect, useMemo, useState } from 'react';
import { AgGridReact } from 'ag-grid-react';
import { ModuleRegistry, AllCommunityModule } from 'ag-grid-community';
import { useAggregates } from './useAggregates.js';
import DimensionPicker, { labelDimension } from './DimensionPicker.jsx';
import RecordsGrid from './RecordsGrid.jsx';

ModuleRegistry.registerModules([AllCommunityModule]);

const numberFormatter = new Intl.NumberFormat('en-US', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

function HierarchyCell(props) {
  const { data } = props;
  const isPinnedTotal = props.node.rowPinned === 'top';
  if (isPinnedTotal) {
    return <span className="hierarchy-cell total">TOTAL</span>;
  }
  return (
    <span className="hierarchy-cell" style={{ paddingLeft: `${(data.level - 1) * 22}px` }}>
      {data.hasChildren ? (
        <button
          type="button"
          className="expander"
          onClick={() => props.context.toggleExpanded(data.key)}
          aria-label={data.expanded ? 'collapse' : 'expand'}
        >
          {data.expanded ? '▾' : '▸'}
        </button>
      ) : (
        <span className="expander-spacer" />
      )}
      {data.name}
    </span>
  );
}

export default function App() {
  const { root, rows, connected, toggleExpanded, hierarchy, setHierarchy, reconfiguring } = useAggregates();
  const [tab, setTab] = useState('aggregates');
  const [dimensions, setDimensions] = useState([]);

  useEffect(() => {
    fetch('/api/dimensions')
      .then((res) => res.json())
      .then(setDimensions)
      .catch((err) => console.error('[risk-ui] dimensions load failed', err));
  }, []);

  const columnDefs = useMemo(
    () => [
      {
        field: 'name',
        headerName: hierarchy.length ? hierarchy.map(labelDimension).join(' / ') : 'Rows',
        cellRenderer: HierarchyCell,
        flex: 2,
        minWidth: 280,
      },
      {
        field: 'riskMeasureSum',
        headerName: 'Risk (sum)',
        type: 'rightAligned',
        flex: 1,
        valueFormatter: (p) => (p.value == null ? '' : numberFormatter.format(p.value)),
        cellClassRules: { negative: (p) => p.value < 0 },
        enableCellChangeFlash: true,
      },
      {
        field: 'tradeCount',
        headerName: 'Trades (EOD)',
        type: 'rightAligned',
        flex: 1,
        enableCellChangeFlash: true,
      },
    ],
    [hierarchy],
  );

  const getRowId = useCallback((params) => params.data.key, []);
  const pinnedTopRowData = useMemo(() => (root ? [root] : []), [root]);

  return (
    <div className="app">
      <header>
        <span className="brand">RISK AGGREGATOR</span>
        <nav className="tabs">
          <button
            type="button"
            className={tab === 'aggregates' ? 'tab active' : 'tab'}
            onClick={() => setTab('aggregates')}
          >
            Aggregated Risk
          </button>
          <button type="button" className={tab === 'records' ? 'tab active' : 'tab'} onClick={() => setTab('records')}>
            Raw Records
          </button>
        </nav>
        <span className={connected ? 'status live' : 'status down'}>{connected ? '● live' : '○ disconnected'}</span>
      </header>

      {tab === 'aggregates' ? (
        <div className="workspace">
          <DimensionPicker
            available={dimensions}
            hierarchy={hierarchy}
            onApply={setHierarchy}
            applying={reconfiguring}
          />
          <div className="panel grid-panel">
            <div className="grid-container">
              <AgGridReact
                rowData={rows}
                columnDefs={columnDefs}
                getRowId={getRowId}
                pinnedTopRowData={pinnedTopRowData}
                context={{ toggleExpanded }}
                animateRows={false}
                headerHeight={36}
                rowHeight={30}
              />
            </div>
          </div>
        </div>
      ) : (
        <div className="workspace">
          <div className="panel grid-panel full-width">
            <RecordsGrid active={tab === 'records'} />
          </div>
        </div>
      )}
    </div>
  );
}
