package io.nekohasekai.sfa.database

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TemplateProfileSourceTest {
    @Test
    fun emptyOverridePreservesOriginalSource() {
        val original = """{"_extra":{"sub_urls":[["Original","https://example.invalid/sub"]],"regions":[]}}"""
        assertEquals(original, TemplateProfileSource.overrideSubscriptions(original, listOf("", "  ")))
    }

    @Test
    fun overridePreservesOtherTemplateFields() {
        val result = JSONObject(TemplateProfileSource.overrideSubscriptions(
            """{"_extra":{"regions":["test"],"sub_urls":[]},"outbounds":[]}""",
            listOf(" https://example.invalid/a?token=fake ", "https://example.invalid/b"),
        ))
        val extra = result.getJSONObject("_extra")
        assertEquals("test", extra.getJSONArray("regions").getString(0))
        assertEquals(2, extra.getJSONArray("sub_urls").length())
        assertTrue(result.has("outbounds"))
        assertEquals("compiled", render(result.toString()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidEnteredURLIsNotSilentlyDiscarded() {
        TemplateProfileSource.overrideSubscriptions("{}", listOf("https://example.invalid/a", "not-a-url"))
    }

    private fun render(source: String) = TemplateProfileSource.render(source, { "compiled" }, {})

    @Test
    fun noUsableSubscriptionsRemainDrafts() {
        assertNull(render("""{"_extra":{}}"""))
        assertNull(render("""{"_extra":{"sub_urls":[["name",""],"https://"]}}"""))
        assertNull(render("""{"_extra":{"sub_urls":["https://example.invalid/a"]}}"""))
        assertEquals("compiled", render("""{"_extra":{"sub_urls":[["name","https://example.invalid/a"]]}}"""))
    }

    @Test
    fun plainTailnetConfigIsValidatedUnchangedWithoutFetchingSubscriptions() {
        val source = """{ "endpoints": [{"type":"tailscale","tag":"tailnet"}], "outbounds":[] }"""
        var checked = ""
        assertEquals(source, TemplateProfileSource.render(source, { error("Unexpected compile") }, { checked = it }))
        assertEquals(source, checked)
    }

    @Test(expected = IllegalArgumentException::class)
    fun plainConfigRejectsSubscriptionOverrides() {
        TemplateProfileSource.overrideSubscriptions("{}", listOf("https://example.invalid/sub"))
    }

    @Test(expected = IllegalStateException::class)
    fun invalidPlainConfigFailsValidation() {
        TemplateProfileSource.render("{}", { "compiled" }, { error("Invalid config") })
    }

    @Test(expected = IllegalStateException::class)
    fun failedSubscriptionNeverFallsBackToPlainConfig() {
        val source = """{"_extra":{"sub_urls":[["name","https://example.invalid/a"]]}}"""
        TemplateProfileSource.render(source, { error("Network failure") }, {})
    }

    @Test(expected = IllegalArgumentException::class)
    fun remotePlainRefreshCannotIntroduceSubscriptionRequests() {
        TemplateProfileSource.render("""{"_extra":{}}""", { "compiled" }, {}, plainOnly = true)
    }

    @Test(expected = org.json.JSONException::class)
    fun malformedExtraIsNotPlain() {
        render("""{"_extra":null}""")
    }

    @Test(expected = org.json.JSONException::class)
    fun invalidTemplateIsNotSilentlyReplacedDuringOverride() {
        TemplateProfileSource.overrideSubscriptions("not-json", listOf("https://example.invalid/a"))
    }
}
