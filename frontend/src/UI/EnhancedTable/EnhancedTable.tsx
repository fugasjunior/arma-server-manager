import TableContainer from '@mui/material/TableContainer';
import Table from '@mui/material/Table';
import TableGhosts from '../TableSkeletons.tsx';
import Fuse from 'fuse.js';
import {getComparator} from '../../util/tableUtils.ts';
import {ChangeEvent, ReactNode, useState} from 'react';
import EnhancedTableHead from './EnhancedTableHead.tsx';
import {EnhancedTableBottomControls} from './EnhancedTableBottomControls.tsx';
import {EnhancedTableBody} from './EnhancedTableBody.tsx';
import {EnhancedTableTopControls} from './EnhancedTableTopControls.tsx';

export type EnhancedTableRow = {
    id: string | number;
    cells: Array<EnhancedTableCell>;
};

export type EnhancedTableCell = {
    id: string;
    value: string | number | boolean | Date;
    displayValue?: string | number | boolean | Date | ReactNode;
};

export type EnhancedTableHeadCell = {
    id: string;
    label: string;
    type?: 'text' | 'numeric' | 'date';
    disablePadding?: boolean;
    sortable?: boolean;
    searchable?: boolean;
};

type EnhancedTableProps = {
    id: string;
    rows: Array<EnhancedTableRow>;
    selectedRowIds?: Array<string | number>;
    title: string;
    headCells: Array<EnhancedTableHeadCell>;
    onRowSelect?: (rowId: string | number) => void;
    onSelectAllRowsClick?: (event: ChangeEvent<HTMLInputElement>) => void;
    selectable?: boolean;
    loading?: boolean;
    defaultSortColumnId?: string;
    customTopControls?: ReactNode;
    customLeadingControls?: ReactNode;
    customFilterControls?: ReactNode;
    customBottomControls?: ReactNode;
};

const getRowsPerPageLocalStorageKey = (id: string) => id + '_rows_per_page';

export const EnhancedTable = ({
    id,
    rows,
    selectedRowIds = [],
    title,
    headCells,
    onRowSelect = () => {},
    onSelectAllRowsClick = () => {},
    selectable = true,
    loading,
    defaultSortColumnId,
    customTopControls,
    customLeadingControls,
    customFilterControls,
    customBottomControls,
}: EnhancedTableProps) => {
    const [searchTerm, setSearchTerm] = useState<string>('');
    const [pageNumber, setPageNumber] = useState<number>(0);
    const [rowsPerPage, setRowsPerPage] = useState<number>(getInitialRowsPerPage());
    const [orderByColumnId, setOrderByColumnId] = useState<string>(defaultSortColumnId ?? headCells[0].id);
    const [order, setOrder] = useState<'asc' | 'desc'>('asc');

    const searchableColumnNames = headCells
        .filter((cell) => cell.searchable)
        .map((searchableCell) => {
            return {
                name: searchableCell.id,
                getFn: (row: EnhancedTableRow) => {
                    const targetCell = row.cells.find((cell) => cell.id === searchableCell.id);
                    if (!targetCell) {
                        throw new Error('Cell to search text in was not found.');
                    }
                    return targetCell.value.toString();
                },
            };
        });

    function getInitialRowsPerPage() {
        const rowsPerPageSetting = localStorage.getItem(getRowsPerPageLocalStorageKey(id));
        if (rowsPerPageSetting === null) {
            return 15;
        }

        const rowsPerPage = Number(rowsPerPageSetting);
        if (isNaN(rowsPerPage)) {
            localStorage.removeItem(getRowsPerPageLocalStorageKey(id));
            return 15;
        }

        return rowsPerPage;
    }

    const getFilteredRows = () => {
        if (searchTerm) {
            const fuse = new Fuse(rows, {keys: searchableColumnNames, threshold: 0.3, ignoreLocation: true});
            const searched = fuse.search(searchTerm);
            return searched.map((o) => o.item);
        }
        return rows.sort(getComparator(order, orderByColumnId, headCells));
    };

    const getPaginatedRows = () => {
        if (rowsPerPage === -1) return getFilteredRows();
        return getFilteredRows().slice(pageNumber * rowsPerPage, pageNumber * rowsPerPage + rowsPerPage);
    };

    // Avoid a layout jump when reaching the last page with empty rows.
    const emptyRowsCount = pageNumber > 0 ? Math.max(0, (1 + pageNumber) * rowsPerPage - rows.length) : 0;

    const handleSortColumnClicked = (columnId: string) => {
        const isAlreadySelectedAndAscending = orderByColumnId === columnId && order === 'asc';
        setOrder(isAlreadySelectedAndAscending ? 'desc' : 'asc');
        setOrderByColumnId(columnId);
    };

    const handlePageChange = (newPage: number) => {
        setPageNumber(newPage);
    };

    const handleRowsPerPageChange = (event: ChangeEvent<HTMLInputElement>) => {
        const rowsPerPage = event.target.value;
        localStorage.setItem(getRowsPerPageLocalStorageKey(id), rowsPerPage);

        setRowsPerPage(parseInt(rowsPerPage, 10));
        setPageNumber(0);
    };

    const handleSearchTermChange = (newSearchTerm: string) => {
        setSearchTerm(newSearchTerm);
    };

    return (
        <>
            <EnhancedTableTopControls
                selectedRowsCount={selectedRowIds.length}
                searchTerm={searchTerm}
                title={title}
                onSearchChange={handleSearchTermChange}
                customControls={customTopControls}
                customLeadingControls={customLeadingControls}
                customFilterControls={customFilterControls}
            />
            <TableContainer>
                <Table sx={{minWidth: 750}} aria-labelledby="tableTitle" size="small">
                    <EnhancedTableHead
                        numSelected={selectedRowIds.length}
                        order={order}
                        orderBy={orderByColumnId}
                        onSelectAllClick={onSelectAllRowsClick}
                        onRequestSort={handleSortColumnClicked}
                        rowCount={rows.length}
                        headCells={headCells}
                        search={searchTerm}
                        selectable={selectable}
                    />
                    {!loading && (
                        <EnhancedTableBody
                            rows={getPaginatedRows()}
                            selectedRowIds={selectedRowIds}
                            emptyRowsCount={emptyRowsCount}
                            onRowSelect={onRowSelect}
                            selectable={selectable}
                        />
                    )}
                </Table>
                <TableGhosts display={!!loading} count={15} />
            </TableContainer>
            <EnhancedTableBottomControls
                totalRowsCount={getFilteredRows().length}
                rowsPerPage={rowsPerPage}
                pageNumber={pageNumber}
                onPageChange={handlePageChange}
                onRowsPerPageChange={handleRowsPerPageChange}
                customControls={customBottomControls}
            />
        </>
    );
};
