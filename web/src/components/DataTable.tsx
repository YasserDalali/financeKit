import { useState } from 'react'
import { flexRender, getCoreRowModel, getFilteredRowModel, getSortedRowModel, useReactTable, type ColumnDef, type SortingState } from '@tanstack/react-table'
import { ArrowDown, ArrowUp, ChevronLeft, ChevronRight, Search } from 'lucide-react'
import { Input } from '@/components/ui/input'
import { Button } from '@/components/ui/button'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { cn } from '@/lib/utils'

type ServerPage = { page: number; totalPages: number; totalElements: number; onPage: (page: number) => void }

type Props<T> = {
  columns: ColumnDef<T, any>[]
  data: T[]
  /** server-side paging from PageMeta; omit for client-only tables */
  paging?: ServerPage
  empty?: string
  onRowClick?: (row: T) => void
  /** shows a search box that filters rows on every column */
  searchable?: boolean
}

/** Sortable table (TanStack Table + shadcn). Numeric columns: set meta: { numeric: true } to right-align. */
export function DataTable<T>({ columns, data, paging, empty = 'Nothing yet.', onRowClick, searchable }: Props<T>) {
  const [sorting, setSorting] = useState<SortingState>([])
  const [globalFilter, setGlobalFilter] = useState('')
  const table = useReactTable({ data, columns, state: { sorting, globalFilter }, onSortingChange: setSorting, onGlobalFilterChange: setGlobalFilter,
    getCoreRowModel: getCoreRowModel(), getSortedRowModel: getSortedRowModel(), getFilteredRowModel: getFilteredRowModel() })

  return (
    <div className="space-y-3">
      {searchable && (
        <div className="relative max-w-xs">
          <Search className="absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-muted-foreground" />
          <Input value={globalFilter} onChange={(e) => setGlobalFilter(e.target.value)} placeholder="Search" aria-label="Search table" className="pl-8" />
        </div>
      )}
      <div className="overflow-x-auto border">
        <Table>
          <TableHeader>
            {table.getHeaderGroups().map((hg) => (
              <TableRow key={hg.id}>
                {hg.headers.map((h) => {
                  const numeric = (h.column.columnDef.meta as { numeric?: boolean } | undefined)?.numeric
                  const sorted = h.column.getIsSorted()
                  return (
                    <TableHead key={h.id} className={cn(numeric && 'text-right')}>
                      {h.isPlaceholder ? null : h.column.getCanSort() ? (
                        <button className={cn('inline-flex items-center gap-1 hover:text-foreground', numeric && 'flex-row-reverse')} onClick={h.column.getToggleSortingHandler()}>
                          {flexRender(h.column.columnDef.header, h.getContext())}
                          {sorted === 'asc' ? <ArrowUp className="size-3" /> : sorted === 'desc' ? <ArrowDown className="size-3" /> : null}
                        </button>
                      ) : flexRender(h.column.columnDef.header, h.getContext())}
                    </TableHead>
                  )
                })}
              </TableRow>
            ))}
          </TableHeader>
          <TableBody>
            {table.getRowModel().rows.length ? table.getRowModel().rows.map((r) => (
              <TableRow key={r.id} onClick={onRowClick ? () => onRowClick(r.original) : undefined} className={cn(onRowClick && 'cursor-pointer')}>
                {r.getVisibleCells().map((c) => (
                  <TableCell key={c.id} className={cn((c.column.columnDef.meta as { numeric?: boolean } | undefined)?.numeric && 'text-right tabular-nums')}>
                    {flexRender(c.column.columnDef.cell, c.getContext())}
                  </TableCell>
                ))}
              </TableRow>
            )) : (
              <TableRow><TableCell colSpan={columns.length} className="h-20 text-center text-muted-foreground">{empty}</TableCell></TableRow>
            )}
          </TableBody>
        </Table>
      </div>
      {paging && paging.totalPages > 1 && (
        <div className="flex items-center justify-end gap-2 text-sm text-muted-foreground">
          <span>Page {paging.page + 1} of {paging.totalPages} · {paging.totalElements} rows</span>
          <Button variant="outline" size="icon" aria-label="Previous page" disabled={paging.page === 0} onClick={() => paging.onPage(paging.page - 1)}><ChevronLeft /></Button>
          <Button variant="outline" size="icon" aria-label="Next page" disabled={paging.page + 1 >= paging.totalPages} onClick={() => paging.onPage(paging.page + 1)}><ChevronRight /></Button>
        </div>
      )}
    </div>
  )
}
