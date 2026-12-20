package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

private data class Row(val id: Int, val name: String)

class RichTableInitializationTest : FunSpec({
    test("constructs inside a binding pass before managed children initialize") {
        runTest {
            val host = ComponentTestHost(this)
            lateinit var table: RichTable<Row, Int>

            host.renderBindingPass {
                table = host.richTable(
                    caption = "Rows",
                    idOf = Row::id,
                    columns = listOf(richTableColumn(Row::name)),
                    dataProvider = RichTableDataProvider {
                        RichTablePage(emptyList(), pageIndex = 0, pageSize = 25, totalItems = 0, totalPages = 0)
                    },
                )
            }

            table.pageSize shouldBe 25
            delay(1)
            host.renderBindingPass {}
        }
    }
})