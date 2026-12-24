package com.zolie.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class VideoStringsTest {
    /** Each string's name and the format arguments it takes. */
    private fun read(folder: String): Map<String, List<String>> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings_video.xml"))
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.associate { element ->
            val text = element.textContent.replace("%%", "")
            element.getAttribute("name") to Regex("""%(\d+\$)?[a-zA-Z]""").findAll(text).map { it.value }.sorted().toList()
        }
    }

    @Test
    fun khmerHasTheSameKeysAndFormatArguments() {
        val english = read("values")

        assertTrue(english.isNotEmpty())
        assertEquals(english, read("values-km"))
    }
}
