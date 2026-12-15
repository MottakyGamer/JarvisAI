package app.shilex.android.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InternetToolsTest {
    @Test
    fun newsToolDeclaresTopicRegionAndLimit() {
        val declaration = NewsTools.all().single().declaration()
        assertEquals("read_latest_news", declaration.getString("name"))
        val properties = declaration.getJSONObject("parameters").getJSONObject("properties")
        assertTrue(properties.has("topic"))
        assertTrue(properties.has("region"))
        assertTrue(properties.has("limit"))
    }

    @Test
    fun publicWebToolsDeclareSearchAndPageReading() {
        val tools = WebTools.all().associateBy { it.name }
        assertTrue(tools.containsKey("search_web"))
        assertTrue(tools.containsKey("read_webpage"))
        val search = tools.getValue("search_web").declaration()
        assertTrue(search.getJSONObject("parameters").getJSONObject("properties").has("query"))
        val read = tools.getValue("read_webpage").declaration()
        assertTrue(read.getJSONObject("parameters").getJSONObject("properties").has("url"))
    }

    @Test
    fun referenceToolRequiresTopicAndSupportsBanglaAndEnglish() {
        val declaration = ResearchTools.all().single().declaration()
        assertEquals("lookup_reference", declaration.getString("name"))
        val parameters = declaration.getJSONObject("parameters")
        assertTrue(parameters.getJSONArray("required").toString().contains("topic"))
        val languages = parameters.getJSONObject("properties").getJSONObject("language").getJSONArray("enum")
        assertEquals("bn", languages.getString(0))
        assertEquals("en", languages.getString(1))
    }
}
