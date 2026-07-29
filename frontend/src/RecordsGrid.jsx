import { useMemo } from 'react';
import { AgGridReact } from 'ag-grid-react';
import { useRecords } from './useRecords.js';

const numberFormatter = new Intl.NumberFormat('en-US', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const dateFormatter = (p) => (p.value ? new Date(p.value).toISOString().replace('T', ' ').slice(0, 19) : '');

/** Flat, ungrouped trade-level browser over the raw EOD records — the "HistoryRisk" style view. */
export default function RecordsGrid({ active }) {
  const records = useRecords(active);

  const columnDefs = useMemo(
    () => [
      { field: 'tradeId', headerName: 'Trade Id', minWidth: 140 },
      { field: 'book', headerName: 'Book', minWidth: 140 },
      { field: 'desk', headerName: 'Desk', minWidth: 110 },
      { field: 'currency', headerName: 'Currency', minWidth: 100 },
      { field: 'riskFactor', headerName: 'Risk Factor', minWidth: 140 },
      { field: 'tenor', headerName: 'Tenor', minWidth: 80 },
      {
        field: 'notional',
        headerName: 'Notional',
        type: 'rightAligned',
        minWidth: 130,
        valueFormatter: (p) => (p.value == null ? '' : numberFormatter.format(p.value)),
      },
      {
        field: 'riskMeasureValue',
        headerName: 'Risk Measure',
        type: 'rightAligned',
        minWidth: 130,
        valueFormatter: (p) => (p.value == null ? '' : numberFormatter.format(p.value)),
        cellClassRules: { negative: (p) => p.value < 0 },
      },
      { field: 'asOf', headerName: 'As Of', minWidth: 170, valueFormatter: dateFormatter },
    ],
    [],
  );

  const getRowId = useMemo(() => (params) => params.data.tradeId, []);

  return (
    <div className="grid-container">
      <AgGridReact
        rowData={records}
        columnDefs={columnDefs}
        getRowId={getRowId}
        animateRows={false}
        headerHeight={34}
        rowHeight={28}
      />
    </div>
  );
}
