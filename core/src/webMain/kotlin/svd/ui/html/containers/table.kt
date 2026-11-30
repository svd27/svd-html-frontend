package svd.ui.html.containers

import kotlin.reflect.KProperty1
import svd.ui.html.Tag
import web.html.HTMLElement
import web.html.HTMLTableElement
import web.html.HTMLTableCellElement
import web.html.HTMLTableCaptionElement
import web.html.HTMLTableRowElement
import web.html.HTMLTableSectionElement

private const val collectionTableAttribute = "data-collection-table"
private const val collectionTableSectionAttribute = "data-collection-table-section"
private const val columnIndexAttribute = "data-column-index"
private const val columnHeaderAttribute = "data-column-header"

open class Table() : Container<HTMLTableElement>(Tag.Table)

class TableColumn<T> internal constructor(
    val header: String,
    private val renderCell: TableCell.(T) -> Unit
) {
    internal fun render(row: TableRow, item: T, columnIndex: Int) {
        row.cell {
            element.setAttribute(columnIndexAttribute, columnIndex.toString())
            element.setAttribute(columnHeaderAttribute, header)
            renderCell.invoke(this, item)
        }
    }
}

fun <T, V> tableColumn(
    property: KProperty1<T, V>,
    cellFactory: TableCell.(V) -> Unit = { value ->
        element.textContent = value.toString()
    }
): TableColumn<T> = TableColumn(property.name) { item ->
    cellFactory.invoke(this, property.get(item))
}

fun <T> tableColumn(header: String, cellFactory: TableCell.(T) -> Unit): TableColumn<T> =
    TableColumn(header, cellFactory)

fun <T> Table.populate(items: Collection<T>, columns: List<TableColumn<T>>): Table {
    header {
        row {
            columns.forEachIndexed { index, column ->
                headerCell {
                    element.setAttribute(columnIndexAttribute, index.toString())
                    element.setAttribute(columnHeaderAttribute, column.header)
                    element.textContent = column.header
                }
            }
        }
    }
    body {
        items.forEach { item ->
            row {
                columns.forEachIndexed { index, column -> column.render(this, item, index) }
            }
        }
    }
    return this
}

class CollectionTable<T, ID : Any>(
    private val idOf: (T) -> ID,
    columns: List<TableColumn<T>>,
    private val idToString: (ID) -> String = { it.toString() }
) : Table() {
    private val columns = columns.toList()
    private val headerSection = header {}
    private val bodySection = body {}
    private val itemsById = linkedMapOf<ID, T>()
    private val rowsById = linkedMapOf<ID, TableRow>()

    init {
        element.setAttribute(collectionTableAttribute, "true")
        headerSection.element.setAttribute(collectionTableSectionAttribute, "header")
        bodySection.element.setAttribute(collectionTableSectionAttribute, "body")

        val headerRow = headerSection.row {}
        this.columns.forEachIndexed { index, column ->
            headerRow.headerCell {
                element.setAttribute(columnIndexAttribute, index.toString())
                element.setAttribute(columnHeaderAttribute, column.header)
                element.textContent = column.header
            }
        }
    }

    fun setItems(items: Collection<T>): CollectionTable<T, ID> {
        val nextItems = linkedMapOf<ID, T>()
        val rowIds = mutableSetOf<String>()
        items.forEach { item ->
            val id = idOf(item)
            require(!nextItems.containsKey(id)) { "Duplicate table row ID: $id" }
            require(rowIds.add(idToString(id))) { "Row IDs must have unique data-row-id values" }
            nextItems[id] = item
        }

        bodySection.element.textContent = ""
        itemsById.clear()
        rowsById.clear()
        nextItems.forEach { (id, item) ->
            itemsById[id] = item
            rowsById[id] = createRow(id, item)
        }
        return this
    }

    fun add(item: T): TableRow {
        val id = idOf(item)
        require(!itemsById.containsKey(id)) { "A table row with ID $id already exists" }
        require(itemsById.keys.none { idToString(it) == idToString(id) }) {
            "Row IDs must have unique data-row-id values"
        }
        val row = createRow(id, item)
        itemsById[id] = item
        rowsById[id] = row
        return row
    }

    fun update(item: T): Boolean {
        val id = idOf(item)
        val row = rowsById[id] ?: return false
        itemsById[id] = item
        renderItem(row, item)
        return true
    }

    fun remove(id: ID): Boolean {
        val row = rowsById.remove(id) ?: return false
        itemsById.remove(id)
        bodySection.element.removeChild(row.element)
        return true
    }

    operator fun get(id: ID): T? = itemsById[id]

    fun items(): List<T> = itemsById.values.toList()

    fun reorder(ids: List<ID>): CollectionTable<T, ID> {
        val orderedIds = ids.toSet()
        require(
            ids.size == rowsById.size &&
                orderedIds.size == ids.size &&
                orderedIds == rowsById.keys
        ) { "Reordering requires every table row ID exactly once" }

        val orderedRows = ids.map { rowsById.getValue(it) }
        val orderedItems = linkedMapOf<ID, T>()
        val orderedRowMap = linkedMapOf<ID, TableRow>()
        ids.forEach { id ->
            orderedItems[id] = itemsById.getValue(id)
            orderedRowMap[id] = rowsById.getValue(id)
        }

        bodySection.reorderChildren(orderedRows)
        itemsById.clear()
        itemsById.putAll(orderedItems)
        rowsById.clear()
        rowsById.putAll(orderedRowMap)
        return this
    }

    private fun createRow(id: ID, item: T): TableRow {
        val row = bodySection.row {}
        row.element.setAttribute("data-row-id", idToString(id))
        renderItem(row, item)
        return row
    }

    private fun renderItem(row: TableRow, item: T) {
        row.element.textContent = ""
        columns.forEachIndexed { index, column -> column.render(row, item, index) }
    }
}

fun <T, ID : Any> Container<*>.collectionTable(
    idOf: (T) -> ID,
    columns: List<TableColumn<T>>,
    idToString: (ID) -> String = { it.toString() },
    init: CollectionTable<T, ID>.() -> Unit = {}
): CollectionTable<T, ID> = CollectionTable(idOf, columns, idToString).let { child ->
    add(child, init)
    child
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

