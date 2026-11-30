@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import svd.ui.html.nearestCoroutineScope

class AddPolicyTest : FunSpec({
    test("append policy keeps existing children") {
        runTest {
            val parent = Div()

            parent.div { className = "first" }
            parent.div { className = "second" }
            withContext(Dispatchers.Main) { delay(1) }
            runCurrent()

            val html = parent.element.innerHTML.toString()
            html shouldContain "first"
            html shouldContain "second"

            parent.dispose()
        }
    }

    test("remove policy replaces children and disposes removed scope") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(this)
            val parent = root.div { addPolicy = AddPolicy.REMOVE }
            withContext(Dispatchers.Main) { delay(1) }
            runCurrent()

            val first = parent.div { className = "first" }
            first.provideCoroutineScope(parent.element.nearestCoroutineScope())
            val firstScopeJob = first.element.nearestCoroutineScope().coroutineContext[Job]!!
            val childJob = first.element.nearestCoroutineScope().launch { awaitCancellation() }
            runCurrent()

            parent.div { className = "second" }
            withContext(Dispatchers.Main) { delay(1) }
            runCurrent()

            val html = parent.element.innerHTML.toString()
            html shouldNotContain "first"
            html shouldContain "second"

            firstScopeJob.isCancelled shouldBe true
            childJob.isCancelled shouldBe true
            root.element.nearestCoroutineScope().coroutineContext[Job]!!.isActive shouldBe true

            root.dispose()
        }
    }
})