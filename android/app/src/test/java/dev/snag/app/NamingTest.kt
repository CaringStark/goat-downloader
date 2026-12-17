package dev.snag.app

import org.junit.Assert.assertEquals
import org.junit.Test

class NamingTest {
    private fun name(
        template: String = Naming.DEFAULT_TEMPLATE,
        quality: String? = "720p",
        title: String = "Hello world",
        ext: String = "mp4",
    ) = Naming.buildFileName(
        template = template,
        platform = "x",
        id = "1879171794495742015",
        quality = quality,
        author = "sibusawaeiiti",
        title = title,
        ext = ext,
    )

    @Test
    fun defaultTemplateWithQuality() {
        assertEquals("x_1879171794495742015_720p.mp4", name())
    }

    @Test
    fun defaultTemplateWithoutQualityDropsEmptySegment() {
        assertEquals("x_1879171794495742015.mp4", name(quality = null))
    }

    @Test
    fun tokensAreExpandedAndSanitised() {
        assertEquals(
            "x-1879171794495742015-720p.mp4",
            name(template = "{platform}-{id}-{quality}"),
        )
        assertEquals(
            "x-sibusawaeiiti-Hello_world.jpg",
            name(template = "{platform}-{author}-{title}", ext = "jpg"),
        )
    }

    @Test
    fun extensionIsNotDuplicated() {
        assertEquals("x_1879171794495742015_720p.mp4", name(template = "{platform}_{id}_{quality}.{ext}"))
        assertEquals("x_1879171794495742015_720p.mp4", name(template = "{platform}_{id}_{quality}"))
    }

    @Test
    fun blankTemplateFallsBackToDefault() {
        assertEquals("x_1879171794495742015_720p.mp4", name(template = "   "))
    }

    @Test
    fun unsafeTitleCharactersBecomeUnderscores() {
        assertEquals(
            "x-Hello_world_a_b.mp4",
            name(template = "{platform}-{title}", title = "Hello world/a:b"),
        )
    }

    @Test
    fun folderSanitisesNestedAndUnsafeInput() {
        assertEquals("Snag", Naming.sanitizeFolder(""))
        assertEquals("Snag", Naming.sanitizeFolder(".."))
        assertEquals("Snag/Reels", Naming.sanitizeFolder("Snag/Reels"))
        assertEquals("Snag/Reels", Naming.sanitizeFolder(" Snag // Reels "))
        assertEquals("My Folder/Sub", Naming.sanitizeFolder("My Folder/Sub"))
        assertEquals("Reels", Naming.sanitizeFolder("../Reels"))
    }
}
