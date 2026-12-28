package com.wzyplay.store.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PortDataHelperTest {
    @Test fun acceptsNormalRelativePath() {
        val expected = listOf("assets", "data", "file.dat").joinToString(File.separator)
        assertEquals(expected, PortDataHelper.safeArchivePath("assets/data/file.dat"))
    }

    @Test fun rejectsParentTraversal() {
        assertNull(PortDataHelper.safeArchivePath("../outside.txt"))
        assertNull(PortDataHelper.safeArchivePath("assets/../../outside.txt"))
    }

    @Test fun rejectsAbsoluteAndDrivePaths() {
        assertNull(PortDataHelper.safeArchivePath("/etc/passwd"))
        assertNull(PortDataHelper.safeArchivePath("C:\\Windows\\system.ini"))
    }

    @Test fun rejectsEmptyAndDotSegments() {
        assertNull(PortDataHelper.safeArchivePath(""))
        assertNull(PortDataHelper.safeArchivePath("assets/./file.dat"))
        assertNull(PortDataHelper.safeArchivePath("assets//file.dat"))
    }
}
