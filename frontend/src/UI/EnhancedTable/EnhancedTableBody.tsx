import TableRow from '@mui/material/TableRow';
import TableCell from '@mui/material/TableCell';
import Checkbox from '@mui/material/Checkbox';
import config from '../../config.ts';
import TableBody from '@mui/material/TableBody';
import {EnhancedTableRow} from './EnhancedTable.tsx';

type EnhancedTableBodyProps = {
    rows: Array<EnhancedTableRow>;
    selectedRowIds: Array<string | number>;
    emptyRowsCount: number;
    onRowSelect: (rowId: string | number) => void;
    selectable?: boolean;
};

export const EnhancedTableBody = ({
    rows,
    selectedRowIds,
    emptyRowsCount,
    onRowSelect,
    selectable = true,
}: EnhancedTableBodyProps) => {
    const isSelected = (rowId: number | string) => selectedRowIds.indexOf(rowId) !== -1;

    return (
        <TableBody>
            {rows.map((row) => {
                const selected = selectable && isSelected(row.id);
                return (
                    <TableRow
                        key={row.id}
                        data-testid={`row-${row.id}`}
                        hover={selectable}
                        onClick={selectable ? () => onRowSelect(row.id) : undefined}
                        role={selectable ? 'checkbox' : undefined}
                        aria-checked={selectable ? selected : undefined}
                        tabIndex={-1}
                        selected={selected}
                    >
                        {selectable && (
                            <TableCell padding="checkbox">
                                <Checkbox
                                    checked={selected}
                                    color="primary"
                                    slotProps={{
                                        input: {'aria-labelledby': String(row.id)},
                                    }}
                                />
                            </TableCell>
                        )}
                        {row.cells.map((cell, index) => {
                            const valueToShow = cell.displayValue ?? cell.value;
                            if (valueToShow instanceof Date) {
                                return (
                                    <TableCell key={index}>
                                        {valueToShow.toLocaleDateString(undefined, config.dateFormat)}
                                    </TableCell>
                                );
                            }
                            return <TableCell key={index}>{valueToShow}</TableCell>;
                        })}
                    </TableRow>
                );
            })}
            {emptyRowsCount > 0 && (
                <TableRow style={{height: 33 * emptyRowsCount}}>
                    <TableCell colSpan={6} />
                </TableRow>
            )}
        </TableBody>
    );
};
