package com.grash.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextDirectionUtilsTest {

    @Test
    void ltrAndCjkText_untouched() {
        String html = "<p class=\"x\">Pump 3 - 更换水泵</p>";
        assertEquals(html, TextDirectionUtils.transformHtmlText(html));
    }

    @Test
    void arabicText_shapedAndReorderedToVisualOrder() {
        // "سلام" (seen, lam, alef, meem): shaped into presentation forms, lam+alef joined into one ligature, and
        // reversed so a left-to-right engine draws it correctly: isolated meem, lam-alef final, initial seen
        assertEquals("ﻡﻼﺳ", TextDirectionUtils.toVisualOrder("سلام"));
    }

    @Test
    void markupStylesAndAttributes_preserved() {
        String html = "<style>.a{content:'سلام'}</style><div title=\"سلام\">سلام</div><!-- سلام -->";

        String out = TextDirectionUtils.transformHtmlText(html);

        assertTrue(out.startsWith("<style>.a{content:'سلام'}</style><div title=\"سلام\">"), out);
        assertTrue(out.endsWith("</div><!-- سلام -->"), out);
        assertFalse(out.contains(">سلام</div>"), out);
    }
}
