package org.andstatus.todoagenda.week

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** RemoteViews refuses to inflate any other class, which leaves the widget blank on the home screen. */
class WeekWidgetLayoutTest {
    private val allowed =
        setOf(
            "FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout", "AbsoluteLayout",
            "AdapterViewFlipper", "GridView", "ListView", "StackView", "ViewFlipper",
            "AnalogClock", "Button", "Chronometer", "ImageButton", "ImageView", "ProgressBar",
            "TextClock", "TextView", "ViewStub",
        )

    private val res = File("src/main/res")

    private fun parse(file: File): Element = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

    /** Every view class in the layout, with `<include>` replaced by the views of the included layout. */
    private fun tags(e: Element): List<String> {
        if (e.tagName == "include") {
            val name = e.getAttribute("layout").removePrefix("@layout/")
            return tags(parse(File(res, "layout/$name.xml")))
        }
        return listOf(e.tagName) +
            (0 until e.childNodes.length).mapNotNull { e.childNodes.item(it) as? Element }.flatMap { tags(it) }
    }

    private fun checkLayout(name: String) {
        val layout = File(res, "layout/$name.xml")
        withClue(name) {
            layout.exists() shouldBe true
            tags(parse(layout)).filter { it !in allowed } shouldBe emptyList()
        }
    }

    @Test
    fun weekWidgetLayoutUsesOnlyClassesRemoteViewsAllows() {
        checkLayout("widget_week")
    }

    /** Layouts added for the agenda widget's Clean look and its icons-only header. */
    @Test
    fun cleanAgendaLayoutsUseOnlyClassesRemoteViewsAllows() {
        listOf(
            "event_entry_clean",
            "day_header_clean",
            "widget_header_icons_only",
            "widget_scrollable_icons_only",
            "widget_non_scrollable_icons_only",
        ).forEach { checkLayout(it) }
    }

    @Test
    fun everyWeekWidgetLayoutFileUsesOnlyAllowedClasses() {
        val files = File(res, "layout").listFiles { f -> f.name.startsWith("widget_week") }!!
        (files.isNotEmpty()) shouldBe true
        for (f in files) tags(parse(f)).filter { it !in allowed } shouldBe emptyList()
    }

    @Test
    fun theProvidersInitialLayoutIsTheCheckedOne() {
        val info = parse(File(res, "xml/week_appwidget_info.xml"))
        info.getAttribute("android:initialLayout") shouldBe "@layout/widget_week"
    }

    @Test
    fun weekWidgetHasItsOwnPreview() {
        val info = parse(File(res, "xml/week_appwidget_info.xml"))
        info.getAttribute("android:previewImage") shouldBe "@drawable/week_widget_preview"
    }
}
