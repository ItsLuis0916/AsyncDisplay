package dev.luis.asyncDisplay.render;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiLabelTest {

    @AfterEach
    void clear() {
        ApiHooks.reset();
    }

    @Test
    void labelOnATemporaryCarrierAlwaysCountsAsItsClick() {
        assertTrue(ApiHooks.carries("api_npc", true));
    }

    @Test
    void labelOnASavedCarrierCountsOnlyWhenTheCarrierIsMadeClickable() {
        assertFalse(ApiHooks.carries("npc_shop", false));
        ApiHooks.clickable("npc_shop", true);
        assertTrue(ApiHooks.carries("npc_shop", false));
        ApiHooks.forget("npc_shop");
        assertFalse(ApiHooks.carries("npc_shop", false));
    }
}
