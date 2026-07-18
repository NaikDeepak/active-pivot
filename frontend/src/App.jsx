import { useCallback, useMemo } from 'react';
import { AgGridReact } from 'ag-grid-react';
import { ModuleRegistry, AllCommunityModule } from 'ag-grid-community';
import { useAggregates } from './useAggregates.js';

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
  const { root, rows, connected, toggleExpanded } = useAggregates();

  const columnDefs = useMemo(
    () => [
      {
        field: 'name',
        headerName: 'Book / Desk / Risk Factor',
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
    [],
  );

  const getRowId = useCallback((params) => params.data.key, []);
  const pinnedTopRowData = useMemo(() => (root ? [root] : []), [root]);

  return (
    <div className="app">
      <header>
        <h1>Risk Aggregator</h1>
        <span className={connected ? 'status live' : 'status down'}>
          {connected ? '● live' : '○ disconnected'}
        </span>
      </header>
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
  );
}
