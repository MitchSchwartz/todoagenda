package org.andstatus.todoagenda.layout

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The settings lists must offer every layout value, with one label per value. */
class LayoutChoicesTest {
    private val arrays: Element =
        DocumentBuilderFactory
            .newInstance()
            .newDocumentBuilder()
            .parse(File("src/main/res/values/arrays.xml"))
            .documentElement

    private fun items(name: String): List<String> {
        val nodes = arrays.getElementsByTagName("string-array")
        val array = (0 until nodes.length).map { nodes.item(it) as Element }.first { it.getAttribute("name") == name }
        val children = array.getElementsByTagName("item")
        return (0 until children.length).map { children.item(it).textContent.trim() }
    }

    @Test
    fun eventEntryLayoutListOffersCleanAndEveryOtherValue() {
        val values = items("pref_event_entry_layout_values")
        values shouldBe EventEntryLayout.entries.map { it.value }
        withClue("labels") { items("pref_event_entry_layout_entries").size shouldBe values.size }
        EventEntryLayout.fromValue("CLEAN") shouldBe EventEntryLayout.CLEAN
    }

    @Test
    fun widgetHeaderLayoutListOffersIconsOnlyAndEveryOtherValue() {
        val values = items("pref_widget_header_layout_values")
        values shouldBe WidgetHeaderLayout.entries.map { it.value }
        withClue("labels") { items("pref_widget_header_layout_entries").size shouldBe values.size }
        WidgetHeaderLayout.fromValue("ICONS_ONLY") shouldBe WidgetHeaderLayout.ICONS_ONLY
    }

    @Test
    fun unknownStoredLayoutsKeepTheirOldFallbacks() {
        EventEntryLayout.fromValue("nonsense") shouldBe EventEntryLayout.TIME_BELOW_TITLE
        WidgetHeaderLayout.fromValue("nonsense") shouldBe WidgetHeaderLayout.ONE_ROW
    }
}
