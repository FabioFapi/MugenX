package com.rix.mugenx.feature.settings.guide

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The cloud sync guide shows (and copies) the SQL script from the app resources: it must stay the
 * same as proxy/supabase/schema.sql, the copy linked by the docs.
 */
class SupabaseSchemaCopyTest {
    @Test
    fun guideScriptMatchesProxySchema() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        val original = File(root, "proxy/supabase/schema.sql").readText()
        val copy = File(root, "core/resources/src/commonMain/composeResources/files/supabase_schema.sql").readText()
        assertEquals(original, copy, "Copy proxy/supabase/schema.sql to core/resources/.../files/supabase_schema.sql")
    }
}
