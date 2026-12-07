package io.github.bojiunwang.dreambar

import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Font
import java.io.File

class FontBundleVerificationTest {

    @Test
    fun verifyBundledFontsContainExpectedGlyphs() {
        val fontDir = File("src/main/res/font")

        val inter = Font.createFont(Font.TRUETYPE_FONT, File(fontDir, "inter_variable.ttf"))
        assertTrue("Inter must support Latin & digits", inter.canDisplay('A') && inter.canDisplay('0'))

        val varela = Font.createFont(Font.TRUETYPE_FONT, File(fontDir, "varela_round.ttf"))
        assertTrue("Varela Round must support Latin & digits", varela.canDisplay('A') && varela.canDisplay('0'))

        val notoTc = Font.createFont(Font.TRUETYPE_FONT, File(fontDir, "noto_sans_tc.ttf"))
        assertTrue(
            "Noto Sans TC must contain full Traditional Chinese glyphs (心願粉圓體), glyphs=${notoTc.numGlyphs}",
            notoTc.canDisplay('心') && notoTc.canDisplay('願') && notoTc.canDisplay('粉') && notoTc.canDisplay('圓') && notoTc.canDisplay('體')
        )

        val huninn = Font.createFont(Font.TRUETYPE_FONT, File(fontDir, "huninn.ttf"))
        assertTrue(
            "Huninn must contain full Traditional Chinese glyphs (心願粉圓體), glyphs=${huninn.numGlyphs}",
            huninn.canDisplay('心') && huninn.canDisplay('願') && huninn.canDisplay('粉') && huninn.canDisplay('圓') && huninn.canDisplay('體')
        )

        val emoji = Font.createFont(Font.TRUETYPE_FONT, File(fontDir, "noto_color_emoji.ttf"))
        assertTrue(
            "Noto Color Emoji must contain color emoji glyphs (✨🎉💳)",
            emoji.canDisplay(0x2728) && emoji.canDisplay(0x1F389) && emoji.canDisplay(0x1F4B3)
        )
    }
}
