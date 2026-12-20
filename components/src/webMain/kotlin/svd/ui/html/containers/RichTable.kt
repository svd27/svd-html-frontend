@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import svd.ui.html.SortDirection
import svd.ui.html.SortKey
import svd.ui.html.Tag
import web.html.HTMLDivElement
import web.html.HTMLTableCellElement
import web.keyboard.KeyboardEvent
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

data class RichTablePageRequest(
    val pageIndex: Int,
    val pageSize: Int,
    val sortKey: SortKey?,
    val sortDirection: SortDirection,
) {
    init {
        require(pageIndex >= 0) { "Page index must not be negative" }
        require(pageSize > 0) { "Page size must be greater than zero" }
    }
}

data class RichTablePage<T>(
    val items: List<T>,
    val pageIndex: Int,
    val pageSize: Int,
    val totalItems: Int,
    val totalPages: Int,
)

fun interface RichTableDataProvider<T> {
    suspend fun getPage(request: RichTablePageRequest): RichTablePage<T>
}

typealias RichTableSortIconRenderer = Span.(SortDirection?) -> Unit

enum class RichTablePageControl {
    PREVIOUS,
    NEXT,
}

typealias RichTablePageIconRenderer = Span.(RichTablePageControl) -> Unit

class RichTableConfig<T, ID : Any> private constructor(
    val caption: String,
    val idOf: (T) -> ID,
    columns: List<RichTableColumn<T>>,
    val dataProvider: RichTableDataProvider<T>,
    sortKeys: Set<SortKey>,
    val pageSize: Int,
    val sortIconRenderer: RichTableSortIconRenderer?,
    val pageIconRenderer: RichTablePageIconRenderer?,
    val idToString: (ID) -> String,
    val onEdit: suspend (T) -> Unit,
    val onSelectionChange: (T?) -> Unit,
    val onError: (Exception) -> Unit,
    val id: String,
) {
    val columns: List<RichTableColumn<T>> = columns.toList()
    val sortKeys: Set<SortKey> = sortKeys.toSet()

    class Builder<T, ID : Any> {
        var caption: String = ""
        var idOf: ((T) -> ID)? = null
        var columns: List<RichTableColumn<T>> = emptyList()
        var dataProvider: RichTableDataProvider<T>? = null
        var sortKeys: Set<SortKey> = emptySet()
        var pageSize: Int = 25
        var sortIconRenderer: RichTableSortIconRenderer? = null
        var pageIconRenderer: RichTablePageIconRenderer? = null
        var idToString: (ID) -> String = { it.toString() }
        var onEdit: suspend (T) -> Unit = {}
        var onSelectionChange: (T?) -> Unit = {}
        var onError: (Exception) -> Unit = {}
        var id: String = ""

        fun build(): RichTableConfig<T, ID> {
            require(caption.isNotBlank()) { "A rich table caption must not be blank" }
            val idSelector = requireNotNull(idOf) { "A rich table ID selector must be configured" }
            require(columns.isNotEmpty()) { "A rich table must have at least one column" }
            require(columns.map(RichTableColumn<T>::key).distinct().size == columns.size) {
                "Rich table column keys must be unique"
            }
            require(columns.count(RichTableColumn<T>::selectable) <= 1) {
                "A rich table can have at most one selectable column"
            }
            require(columns.all { !it.selectable || it.renderEditor == null }) {
                "A selectable rich table column cannot be editable"
            }
            val provider = requireNotNull(dataProvider) { "A rich table data provider must be configured" }
            require(sortKeys.map(SortKey::name).distinct().size == sortKeys.size) {
                "Rich table sort key names must be unique"
            }
            require(sortKeys.all { sortKey -> columns.any { it.key == sortKey.name } }) {
                "Every rich table sort key must match a column key"
            }
            require(pageSize > 0) { "A rich table page size must be greater than zero" }

            return RichTableConfig(
                caption = caption,
                idOf = idSelector,
                columns = columns,
                dataProvider = provider,
                sortKeys = sortKeys,
                pageSize = pageSize,
                sortIconRenderer = sortIconRenderer,
                pageIconRenderer = pageIconRenderer,
                idToString = idToString,
                onEdit = onEdit,
                onSelectionChange = onSelectionChange,
                onError = onError,
                id = id,
            )
        }
    }
}

class RichTableColumn<T> internal constructor(
    val key: String,
    val header: String,
    val rowHeader: Boolean,
    val selectable: Boolean,
    internal val renderCell: Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit,
    internal val renderEditor: (Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit)? = null,
)

fun <T, V> richTableColumn(
    property: KProperty1<T, V>,
    header: String = property.name,
    formatter: (V) -> String = { it.toString() },
    rowHeader: Boolean = false,
    renderer: (Container<HTMLDivElement>.(V) -> Unit)? = null,
    editor: (Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit)? = null,
    edit: ((T, String) -> T?)? = null,
): RichTableColumn<T> = richTablePropertyColumn(
    property = property,
    header = header,
    formatter = formatter,
    rowHeader = rowHeader,
    renderer = renderer,
    editor = editor,
    edit = edit,
    selectable = false,
)

fun <T, V> richTableColumn(
    property: KProperty1<T, V>,
    header: String = property.name,
    formatter: (V) -> String = { it.toString() },
    rowHeader: Boolean = false,
    renderer: (Container<HTMLDivElement>.(V) -> Unit)? = null,
    editor: (Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit)? = null,
    edit: ((T, String) -> T?)? = null,
    selectable: Boolean,
): RichTableColumn<T> = richTablePropertyColumn(
    property = property,
    header = header,
    formatter = formatter,
    rowHeader = rowHeader,
    renderer = renderer,
    editor = editor,
    edit = edit,
    selectable = selectable,
)

private fun <T, V> richTablePropertyColumn(
    property: KProperty1<T, V>,
    header: String,
    formatter: (V) -> String,
    rowHeader: Boolean,
    renderer: (Container<HTMLDivElement>.(V) -> Unit)?,
    editor: (Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit)?,
    edit: ((T, String) -> T?)?,
    selectable: Boolean,
): RichTableColumn<T> {
    val renderCell: Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit = { item, _ ->
        val value = property.get(item)
        if (renderer == null) element.textContent = formatter(value)
        else renderer.invoke(this, value)
    }
    val renderEditor = editor ?: edit?.let { editValue ->
        val defaultEditor: Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit = { item, onUpdate ->
            textInput("") {
                value = formatter(property.get(item))
                element.setAttribute("aria-label", header)
            }.onEvent {
                change { event ->
                    editValue(item, value)?.let { c ->
                        onUpdate(c)
                    }
                }
            }
        }
        defaultEditor
    }
    require(!selectable || renderEditor == null) { "A selectable rich table column cannot be editable" }
    return RichTableColumn(property.name, header, rowHeader, selectable, renderCell, renderEditor)
}

fun <T> richTableColumn(
    key: String,
    header: String,
    rowHeader: Boolean = false,
    editor: (Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit)? = null,
    renderCell: Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit
): RichTableColumn<T> = richTableColumn(
    key = key,
    header = header,
    rowHeader = rowHeader,
    editor = editor,
    selectable = false,
    renderCell = renderCell,
)

fun <T> richTableColumn(
    key: String,
    header: String,
    rowHeader: Boolean = false,
    editor: (Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit)? = null,
    selectable: Boolean,
    renderCell: Container<HTMLDivElement>.(T, (T) -> Unit) -> Unit,
): RichTableColumn<T> {
    require(key.isNotBlank()) { "A rich table column key must not be blank" }
    require(!selectable || editor == null) { "A selectable rich table column cannot be editable" }
    return RichTableColumn(key, header, rowHeader, selectable, renderCell, editor)
}

class RichTable<T, ID : Any>(
    config: RichTableConfig<T, ID>,
) : CustomComponent<HTMLDivElement>(Tag.Div, config.id) {
    private val idOf = config.idOf
    private val columns = config.columns
    private val dataProvider = config.dataProvider
    private val sortKeysByName = config.sortKeys.associateBy(SortKey::name)
    private val sortIconRenderer = config.sortIconRenderer
    private val pageIconRenderer = config.pageIconRenderer
    private val idToString = config.idToString
    private val onEdit = config.onEdit
    var onSelectionChange: (T?) -> Unit = config.onSelectionChange
    private val onError = config.onError
    private val headerCellsByKey = linkedMapOf<String, TableHeaderCell>()
    private val sortControlsByKey = linkedMapOf<String, Span>()
    private val sortHeaderLabelsByKey = linkedMapOf<String, String>()
    private val sortIndicatorsByKey = linkedMapOf<String, Span>()
    private val rowsById = linkedMapOf<ID, TableRow>()
    private val itemsById = linkedMapOf<ID, T>()
    private val selectableControlsById = linkedMapOf<ID, Div>()
    private var activeSortKey: SortKey? = null
    private var activeSortDirection = SortDirection.ASCENDING
    private var pageSizeValue = config.pageSize
    private var totalItemsValue = 0
    private var totalPagesValue = 1
    private var pageRequestId = 0
    private var selectedRowId: ID? = null
    private var selectedItemValue: T? = null

    val table: Table = managedComponent(Table::class, ::Table)
    private val bodySection: TableBody
    private val previousLink: A
    private val nextLink: A
    private val pageStatus: Span
    private var pageSizeInput: TextInput? = null

    var currentPage: Int = 1
        private set

    val pageSize: Int
        get() = pageSizeValue

    val totalPages: Int
        get() = maxOf(1, totalPagesValue)

    val totalItems: Int
        get() = totalItemsValue

    val currentSortKey: SortKey?
        get() = activeSortKey

    val currentSortDirection: SortDirection?
        get() = activeSortKey?.let { activeSortDirection }

    val selectedItem: T?
        get() = selectedItemValue

    init {
        addClass("richtable")
        require(config.caption.isNotBlank()) { "A rich table caption must not be blank" }
        require(this.columns.isNotEmpty()) { "A rich table must have at least one column" }
        require(this.columns.map(RichTableColumn<T>::key).distinct().size == this.columns.size) {
            "Rich table column keys must be unique"
        }
        require(this.columns.count(RichTableColumn<T>::selectable) <= 1) {
            "A rich table can have at most one selectable column"
        }
        require(this.columns.all { !it.selectable || it.renderEditor == null }) {
            "A selectable rich table column cannot be editable"
        }
        require(sortKeysByName.size == config.sortKeys.size) { "Rich table sort key names must be unique" }
        require(sortKeysByName.keys.all { key -> this.columns.any { it.key == key } }) {
            "Every rich table sort key must match a column key"
        }
        require(config.pageSize > 0) { "A rich table page size must be greater than zero" }

        table.caption { element.textContent = config.caption }
        val headerSection = table.header {}
        bodySection = table.body {}
        val headerRow = headerSection.row {}
        this.columns.forEach { column ->
            val sortKey = sortKeysByName[column.key]
            headerRow.headerCell {
                element.setAttribute("scope", "col")
                element.setAttribute("data-column-key", column.key)
                headerCellsByKey[column.key] = this
                if (sortKey == null) {
                    element.textContent = column.header
                } else {
                    val sortControl = span(id = "sort-control") {
                        element.setAttribute("role", "button")
                        element.setAttribute("tabindex", "0")
                        element.setAttribute("data-sort-control-for", column.key)
                        if (sortIconRenderer == null) {
                            element.textContent = column.header
                        } else {
                            span(id = "sort-label") { +column.header }
                            sortIndicatorsByKey[column.key] = span(id = "sort-indicator") {
                                element.setAttribute("data-sort-indicator-for", column.key)
                            }
                        }
                    }
                    sortControl.onEvent {
                        click { sortBy(sortKey) }
                        keyDown { event ->
                            val key = event.unsafeCast<KeyboardEvent>().key
                            if (key == "Enter" || key == " ") {
                                event.preventDefault()
                                sortBy(sortKey)
                            }
                        }
                    }
                    sortControlsByKey[column.key] = sortControl
                    sortHeaderLabelsByKey[column.key] = column.header
                }
            }
        }

        val pagination = tag(Tag.Nav)
        pagination.element.setAttribute("aria-label", "Table pagination")
        previousLink = pagination.a {
            href = "#"
            element.setAttribute("data-page-control", "previous")
            element.setAttribute("aria-label", "Previous page")
            pageIconRenderer?.let { renderer ->
                span {
                    element.setAttribute("aria-hidden", "true")
                    element.setAttribute("data-page-icon-for", "previous")
                    renderer.invoke(this, RichTablePageControl.PREVIOUS)
                }
            }
            span { element.textContent = "Previous" }
        }
        previousLink.onClick { event ->
            event.preventDefault()
            previousPage()
        }
        pageStatus = pagination.span {
            element.setAttribute("aria-live", "polite")
        }
        nextLink = pagination.a {
            href = "#"
            element.setAttribute("data-page-control", "next")
            element.setAttribute("aria-label", "Next page")
            pageIconRenderer?.let { renderer ->
                span {
                    element.setAttribute("aria-hidden", "true")
                    element.setAttribute("data-page-icon-for", "next")
                    renderer.invoke(this, RichTablePageControl.NEXT)
                }
            }
            span { element.textContent = "Next" }
        }
        nextLink.onClick { event ->
            event.preventDefault()
            nextPage()
        }
        pagination.span {
            element.setAttribute("data-page-size-control", "")
            span { element.textContent = "Rows per page: " }
            this@RichTable.pageSizeInput = textInput {
                type = InputType.NUMBER
                element.setAttribute("min", "1")
                element.setAttribute("step", "1")
                element.setAttribute("aria-label", "Rows per page")
                value = pageSizeValue.toString()
                onEvent {
                    change {
                        val requestedSize = value.toIntOrNull()
                        if (requestedSize == null || requestedSize <= 0) {
                            value = pageSizeValue.toString()
                        } else {
                            this@RichTable.setPageSize(requestedSize)
                        }
                    }
                }
            }
        }
        render()
    }

    constructor(
        caption: String,
        idOf: (T) -> ID,
        columns: List<RichTableColumn<T>>,
        dataProvider: RichTableDataProvider<T>,
        sortKeys: Set<SortKey> = emptySet(),
        pageSize: Int = 25,
        idToString: (ID) -> String = { it.toString() },
        onEdit: suspend (T) -> Unit = {},
        onError: (Exception) -> Unit = {},
        id: String = "",
        sortIconRenderer: RichTableSortIconRenderer? = null,
        pageIconRenderer: RichTablePageIconRenderer? = null,
        onSelectionChange: (T?) -> Unit = {},
    ) : this(RichTableConfig.Builder<T, ID>().apply {
        this.caption = caption
        this.idOf = idOf
        this.columns = columns
        this.dataProvider = dataProvider
        this.sortKeys = sortKeys
        this.pageSize = pageSize
        this.sortIconRenderer = sortIconRenderer
        this.pageIconRenderer = pageIconRenderer
        this.idToString = idToString
        this.onEdit = onEdit
        this.onSelectionChange = onSelectionChange
        this.onError = onError
        this.id = id
    }.build())

    fun refresh(): RichTable<T, ID> {
        requestCurrentPage()
        return this
    }

    /**
     * Persists an updated item through [onEdit] and rerenders its row when it is on the current page.
     * The persistence callback is invoked even when the item is not currently visible.
     */
    suspend fun updateRow(item: T): RichTable<T, ID> {
        val id = idOf(item)
        onEdit(item)
        if (itemsById.containsKey(id)) itemsById[id] = item
        rowsById[id]?.let { row -> renderItem(row, id, item) }
        if (selectedRowId == id) selectedItemValue = item
        return this
    }

    fun sortBy(key: SortKey): RichTable<T, ID> {
        val sortKey = sortKeysByName[key.name]
            ?: throw IllegalArgumentException("Unknown rich table sort key: ${key.name}")
        if (activeSortKey == key) {
            activeSortDirection = if (activeSortDirection == SortDirection.ASCENDING) {
                SortDirection.DESCENDING
            } else {
                SortDirection.ASCENDING
            }
        } else {
            activeSortKey = sortKey
            activeSortDirection = SortDirection.ASCENDING
        }
        currentPage = 1
        requestCurrentPage()
        return this
    }

    fun sortBy(key: SortKey, direction: SortDirection): RichTable<T, ID> {
        activeSortKey = sortKeysByName[key.name]
            ?: throw IllegalArgumentException("Unknown rich table sort key: ${key.name}")
        activeSortDirection = direction
        currentPage = 1
        requestCurrentPage()
        return this
    }

    fun clearSort(): RichTable<T, ID> {
        activeSortKey = null
        currentPage = 1
        requestCurrentPage()
        return this
    }

    fun clearSelection(): RichTable<T, ID> {
        if (selectedRowId != null) {
            selectedRowId = null
            selectedItemValue = null
            updateSelectionPresentation()
            onSelectionChange(null)
        }
        return this
    }

    /**
     * Applies [id] as the selected row without invoking [onSelectionChange]; use it to restore
     * state-driven selection. The highlight applies immediately for visible rows and is applied
     * again whenever the selected row appears on a later page.
     */
    fun select(id: ID?): RichTable<T, ID> {
        if (selectedRowId == id) return this
        selectedRowId = id
        selectedItemValue = id?.let(itemsById::get)
        updateSelectionPresentation()
        return this
    }

    fun setPage(page: Int): RichTable<T, ID> {
        require(page in 1..totalPages) { "Rich table page must be between 1 and $totalPages" }
        currentPage = page
        requestCurrentPage()
        return this
    }

    fun setPageSize(size: Int): RichTable<T, ID> {
        require(size > 0) { "A rich table page size must be greater than zero" }
        pageSizeValue = size
        currentPage = 1
        requestCurrentPage()
        return this
    }

    fun previousPage(): RichTable<T, ID> {
        if (currentPage > 1) {
            currentPage--
            requestCurrentPage()
        }
        return this
    }

    fun nextPage(): RichTable<T, ID> {
        if (currentPage < totalPages) {
            currentPage++
            requestCurrentPage()
        }
        return this
    }

    private fun requestCurrentPage() {
        render()
        val request = currentPageRequest()
        val requestId = ++pageRequestId
        launchComponentEventHandler { fetchPage(request, requestId) }
    }

    private suspend fun reloadCurrentPage() {
        val request = currentPageRequest()
        val requestId = ++pageRequestId
        fetchPage(request, requestId)
    }

    private fun currentPageRequest() = RichTablePageRequest(
        pageIndex = currentPage - 1,
        pageSize = pageSizeValue,
        sortKey = activeSortKey,
        sortDirection = activeSortDirection,
    )

    private suspend fun fetchPage(request: RichTablePageRequest, requestId: Int) {
        try {
            val page = dataProvider.getPage(request)
            if (requestId == pageRequestId) displayPage(page)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            if (requestId == pageRequestId) onError(failure)
        }
    }

    private fun displayPage(page: RichTablePage<T>) {
        require(page.pageIndex >= 0) { "Page index must not be negative" }
        require(page.pageSize > 0) { "Page size must be greater than zero" }
        require(page.totalItems >= 0) { "Total item count must not be negative" }
        require(page.totalPages >= 0) { "Total page count must not be negative" }
        require(page.items.size <= page.pageSize) { "A page cannot contain more rows than its page size" }

        val rowIds = mutableSetOf<String>()
        page.items.forEach { item ->
            val rowId = idToString(idOf(item))
            require(rowId.isNotBlank()) { "Rich table row IDs must not be blank" }
            require(rowIds.add(rowId)) { "Rich table row IDs must have unique data-row-id values" }
        }

        if (page.totalPages > 0 && page.pageIndex >= page.totalPages) {
            currentPage = page.totalPages
            requestCurrentPage()
            return
        }

        currentPage = page.pageIndex + 1
        pageSizeValue = page.pageSize
        totalItemsValue = page.totalItems
        totalPagesValue = page.totalPages
        rowsById.clear()
        itemsById.clear()
        selectableControlsById.clear()
        bodySection.setText("")
        page.items.forEach { item ->
            val id = idOf(item)
            itemsById[id] = item
            rowsById[id] = createRow(id, item)
            if (id == selectedRowId) selectedItemValue = item
        }
        render()
    }

    private fun createRow(id: ID, item: T): TableRow {
        val rowId = idToString(id)
        val row = bodySection.row(rowId) {}
        row.element.setAttribute("data-row-id", rowId)
        if (columns.any(RichTableColumn<T>::selectable)) {
            row.element.setAttribute("aria-selected", (id == selectedRowId).toString())
        }
        renderItem(row, id, item)
        return row
    }

    private fun renderItem(row: TableRow, id: ID, item: T) {
        row.setText("")
        columns.forEach { column ->
            val renderCell: Container<HTMLTableCellElement>.() -> Unit = {
                element.setAttribute("data-column-key", column.key)
                val display = div {
                    element.setAttribute("data-rich-table-view", "display")
                    column.renderCell.invoke(this, item) { updated -> submitEdit(id, updated) }
                    if (column.selectable) {
                        element.setAttribute("data-select-row", "")
                        element.setAttribute("role", "button")
                        element.setAttribute("tabindex", "0")
                        element.setAttribute("aria-pressed", (id == selectedRowId).toString())
                        onEvent {
                            click { selectRow(id, item) }
                            keyDown { event ->
                                val key = event.unsafeCast<KeyboardEvent>().key
                                if (key == "Enter" || key == " ") {
                                    event.preventDefault()
                                    selectRow(id, item)
                                }
                            }
                        }
                        selectableControlsById[id] = this
                    }
                }
                column.renderEditor?.let { renderEditor ->
                    val editor = div {
                        element.setAttribute("data-rich-table-view", "editor")
                        element.setAttribute("hidden", "")
                        renderEditor.invoke(this, item) { updated -> submitEdit(id, updated) }
                    }
                    var longPressJob: Job? = null

                    fun cancelLongPress() {
                        longPressJob?.cancel()
                        longPressJob = null
                    }

                    fun showEditor() {
                        cancelLongPress()
                        if (display.element.hasAttribute("hidden")) return
                        display.element.setAttribute("hidden", "")
                        editor.element.removeAttribute("hidden")
                        element.setAttribute("data-editing", "true")
                    }

                    onEvent {
                        doubleClick { showEditor() }
                        pointerDown {
                            cancelLongPress()
                            val pressJob = currentCoroutineContext()[Job] ?: return@pointerDown
                            longPressJob = pressJob
                            try {
                                delay(longPressDurationMillis)
                                if (longPressJob === pressJob) {
                                    longPressJob = null
                                    showEditor()
                                }
                            } finally {
                                if (longPressJob === pressJob) longPressJob = null
                            }
                        }
                        pointerUp { cancelLongPress() }
                        pointerCancel { cancelLongPress() }
                        exit { cancelLongPress() }
                    }
                }
            }
            if (column.rowHeader) {
                row.headerCell {
                    element.setAttribute("scope", "row")
                    renderCell()
                }
            } else {
                row.cell { renderCell() }
            }
        }
    }

    private fun submitEdit(id: ID, updated: T) {
        require(idOf(updated) == id) { "Editing a rich table row cannot change its ID" }
        launchComponentEventHandler {
            pageRequestId++
            try {
                onEdit(updated)
                reloadCurrentPage()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                onError(failure)
            }
        }
    }

    private fun selectRow(id: ID, item: T) {
        if (selectedRowId == id) {
            selectedRowId = null
            selectedItemValue = null
        } else {
            selectedRowId = id
            selectedItemValue = item
        }
        updateSelectionPresentation()
        onSelectionChange(selectedItemValue)
    }

    private fun updateSelectionPresentation() {
        rowsById.forEach { (id, row) ->
            row.element.setAttribute("aria-selected", (id == selectedRowId).toString())
        }
        selectableControlsById.forEach { (id, control) ->
            control.element.setAttribute("aria-pressed", (id == selectedRowId).toString())
        }
    }

    private fun render() {
        headerCellsByKey.forEach { (key, headerCell) ->
            val direction = if (activeSortKey?.name == key) activeSortDirection else null
            if (key in sortKeysByName) {
                if (direction == null) headerCell.element.removeAttribute("aria-sort")
                else headerCell.element.setAttribute("aria-sort", direction.ariaSortValue)
            }
            sortControlsByKey[key]?.let { sortControl ->
                val state = when (direction) {
                    SortDirection.ASCENDING -> "currently ascending"
                    SortDirection.DESCENDING -> "currently descending"
                    null -> "not sorted"
                }
                sortControl.element.setAttribute("aria-label", "Sort by ${sortHeaderLabelsByKey[key]}, $state")
            }
            sortIndicatorsByKey[key]?.let { indicator ->
                indicator.setText("")
                indicator.render { sortIconRenderer?.invoke(indicator, direction) }
            }
        }

        pageStatus.element.textContent = "Page $currentPage of $totalPages ($totalItemsValue rows)"
        setLinkEnabled(previousLink, currentPage > 1)
        setLinkEnabled(nextLink, currentPage < totalPages)
        pageSizeInput?.value = pageSizeValue.toString()
    }

    private fun setLinkEnabled(link: A, enabled: Boolean) {
        link.element.setAttribute("aria-disabled", (!enabled).toString())
        if (enabled) link.element.removeAttribute("tabindex")
        else link.element.setAttribute("tabindex", "-1")
    }
}

private const val longPressDurationMillis = 500L

fun <E : web.html.HTMLElement, T, ID : Any> Container<E>.richTable(
    config: RichTableConfig<T, ID>,
    init: RichTable<T, ID>.() -> Unit = {},
): RichTable<T, ID> {
    @Suppress("UNCHECKED_CAST")
    val componentType = RichTable::class as KClass<out RichTable<T, ID>>
    val create: () -> RichTable<T, ID> = { RichTable(config) }
    return if (config.id.isBlank()) {
        managedComponent<RichTable<T, ID>>(componentType, create, init)
    } else {
        managedComponent<RichTable<T, ID>>(config.id, componentType, create, init)
    }
}

fun <E : web.html.HTMLElement, T, ID : Any> Container<E>.richTable(
    caption: String,
    idOf: (T) -> ID,
    columns: List<RichTableColumn<T>>,
    dataProvider: RichTableDataProvider<T>,
    sortKeys: Set<SortKey> = emptySet(),
    pageSize: Int = 25,
    idToString: (ID) -> String = { it.toString() },
    onEdit: suspend (T) -> Unit = {},
    onError: (Exception) -> Unit = {},
    id: String = "",
    sortIconRenderer: RichTableSortIconRenderer? = null,
    pageIconRenderer: RichTablePageIconRenderer? = null,
    onSelectionChange: (T?) -> Unit = {},
    init: RichTable<T, ID>.() -> Unit = {},
): RichTable<T, ID> = richTable(
    RichTableConfig.Builder<T, ID>().apply {
        this.caption = caption
        this.idOf = idOf
        this.columns = columns
        this.dataProvider = dataProvider
        this.sortKeys = sortKeys
        this.pageSize = pageSize
        this.idToString = idToString
        this.onEdit = onEdit
        this.onSelectionChange = onSelectionChange
        this.onError = onError
        this.id = id
        this.sortIconRenderer = sortIconRenderer
        this.pageIconRenderer = pageIconRenderer
    }.build(),
    init,
)

private val SortDirection.ariaSortValue: String
    get() = when (this) {
        SortDirection.ASCENDING -> "ascending"
        SortDirection.DESCENDING -> "descending"
    }