package svd.ui.html

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.Serializable
import web.storage.localStorage

@Serializable
private data class StoredPreferences(val theme: String, val fontSize: Int)

class LocalStorageTest : FunSpec({
    test("stores typed values as JSON and reads them back") {
        val key = localStorageKey<StoredPreferences>("svd-html-test-preferences")
        val preferences = StoredPreferences(theme = "dark", fontSize = 18)

        try {
            LocalStorage.put(key, preferences)

            localStorage.getItem(key.name) shouldBe "{\"theme\":\"dark\",\"fontSize\":18}"
            LocalStorage.get(key) shouldBe preferences
        } finally {
            LocalStorage.remove(key)
        }
    }

    test("returns null for a missing key and removes stored values") {
        val key = localStorageKey<String>("svd-html-test-value")
        LocalStorage.remove(key)

        try {
            LocalStorage.get(key) shouldBe null
            LocalStorage.put(key, "value")
            LocalStorage.remove(key)
            LocalStorage.get(key) shouldBe null
        } finally {
            LocalStorage.remove(key)
        }
    }
})