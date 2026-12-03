// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Español (values/) e inglés (values-en/) tienen exactamente las mismas claves de texto. */
class TranslationsTest {

    private fun names(path: String): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it).attributes.getNamedItem("name").nodeValue }.toSet()
    }

    @Test
    fun mismasClavesEnAmbosIdiomas() {
        val es = names("src/main/res/values/strings.xml")
        val en = names("src/main/res/values-en/strings.xml")
        assertEquals("faltan en inglés", emptySet<String>(), es - en)
        assertEquals("faltan en español", emptySet<String>(), en - es)
    }
}
