package dev.cellguard.app.core

import dev.cellguard.app.core.util.UidValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UidValidatorTest {

    @Test
    fun `regular app uids are accepted`() {
        assertTrue(UidValidator.isAppUid(10000))
        assertTrue(UidValidator.isAppUid(10123))
        assertTrue(UidValidator.isAppUid(19999))
    }

    @Test
    fun `secondary user uids are accepted`() {
        assertTrue(UidValidator.isAppUid(1000000 + 10042))
        assertTrue(UidValidator.isAppUid(10 * 100000 + 10500))
    }

    @Test
    fun `root system and isolated uids are rejected`() {
        assertFalse(UidValidator.isAppUid(0))
        assertFalse(UidValidator.isAppUid(1000))
        assertFalse(UidValidator.isAppUid(2000))
        assertFalse(UidValidator.isAppUid(9999))
        assertFalse(UidValidator.isAppUid(20000))
        assertFalse(UidValidator.isAppUid(90001))
        assertFalse(UidValidator.isAppUid(-5))
    }

    @Test
    fun `interface names are validated`() {
        assertTrue(UidValidator.isValidInterfaceName("rmnet_data0"))
        assertTrue(UidValidator.isValidInterfaceName("v4-rmnet_data0"))
        assertTrue(UidValidator.isValidInterfaceName("ccmni1"))
        assertFalse(UidValidator.isValidInterfaceName(""))
        assertFalse(UidValidator.isValidInterfaceName("rmnet data0"))
        assertFalse(UidValidator.isValidInterfaceName("rmnet;reboot"))
        assertFalse(UidValidator.isValidInterfaceName("a".repeat(16)))
    }
}
