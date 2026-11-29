package svd.ui.html.containers

import kotlin.reflect.KProperty1
import svd.ui.html.Tag
import web.html.HTMLElement
import web.html.HTMLTableElement
import web.html.HTMLTableCellElement
import web.html.HTMLTableCaptionElement
import web.html.HTMLTableRowElement
import web.html.HTMLTableSectionElement

class Table() : Container<HTMLTableElement>(Tag.Table)

class TableColumn<T> internal constructor(
    val header: String,
    private val renderCell: TableRow.(T) -> Unit
) {
    internal fun render(row: TableRow, item: T) {
        renderCell.invoke(row, item)
    }
}

fun <T, V> tableColumn(
    property: KProperty1<T, V>,
    cellFactory: TableCell.(V) -> Unit = { value ->
        element.textContent = value.toString()
    }
): TableColumn<T> = TableColumn(property.name) { item ->
    cell {
        cellFactory.invoke(this, property.get(item))
    }
}

fun <T> Table.populate(items: Collection<T>, columns: List<TableColumn<T>>): Table {
    header {
        row {
            columns.forEach { column ->
                headerCell {
                    element.textContent = column.header
                }
            }
        }
    }
    body {
        items.forEach { item ->
            row {
                columns.forEach { column -> column.render(this, item) }
            }
        }
    }
    return this
}

fun <T : HTMLElement> Container<T>.table(init: Table.() -> Unit): Table = Table().let { child ->
    add(child, init)
    child
}

class TableCaption() : Container<HTMLTableCaptionElement>(Tag.Caption)

class TableHeader() : Container<HTMLTableSectionElement>(Tag.Thead)

class TableBody() : Container<HTMLTableSectionElement>(Tag.Tbody)

class TableFooter() : Container<HTMLTableSectionElement>(Tag.Tfoot)

class TableRow() : Container<HTMLTableRowElement>(Tag.Tr)

class TableHeaderCell() : Container<HTMLTableCellElement>(Tag.Th)

class TableCell() : Container<HTMLTableCellElement>(Tag.Td)

fun Table.caption(init: TableCaption.() -> Unit): TableCaption = TableCaption().let { child ->
    add(child, init)
    child
}

fun Table.header(init: TableHeader.() -> Unit): TableHeader = TableHeader().let { child ->
    add(child, init)
    child
}

fun Table.body(init: TableBody.() -> Unit): TableBody = TableBody().let { child ->
    add(child, init)
    child
}

fun Table.footer(init: TableFooter.() -> Unit): TableFooter = TableFooter().let { child ->
    add(child, init)
    child
}

fun TableHeader.row(init: TableRow.() -> Unit): TableRow = TableRow().let { child ->
    add(child, init)
    child
}

fun TableBody.row(init: TableRow.() -> Unit): TableRow = TableRow().let { child ->
    add(child, init)
    child
}

fun TableFooter.row(init: TableRow.() -> Unit): TableRow = TableRow().let { child ->
    add(child, init)
    child
}

fun TableRow.headerCell(init: TableHeaderCell.() -> Unit): TableHeaderCell = TableHeaderCell().let { child ->
    add(child, init)
    child
}

fun TableRow.cell(init: TableCell.() -> Unit): TableCell = TableCell().let { child ->
    add(child, init)
    child
}

