package com.wzyplay.store.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogModelsTest {
    @Test fun comparesNumericVersionsByComponent() {
        assertTrue(isNewerVersion("1.9.9", "1.10.0"))
        assertTrue(isNewerVersion("2.4", "2.4.1"))
        assertFalse(isNewerVersion("1.10.0", "1.9.9"))
        assertFalse(isNewerVersion("2.4.1", "2.4"))
    }

    @Test fun ignoresMissingAndNonVersionLabels() {
        assertFalse(isNewerVersion("", "2.0"))
        assertFalse(isNewerVersion("1.0", "latest"))
        assertFalse(isNewerVersion("1.0", "última"))
    }

    @Test fun normalizesAccentsForSearch() {
        assertTrue(normalizeSearch("Aplicação") == "aplicacao")
        assertTrue(normalizeSearch("  PRIVACIDADE ") == "privacidade")
    }
}
