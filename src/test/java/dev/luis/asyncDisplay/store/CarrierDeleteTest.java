package dev.luis.asyncDisplay.store;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class CarrierDeleteTest {

    private static final String CARRIER = "type: NPC\nposition: {world: world, x: 5, y: 64, z: 5}\n";
    private static final String LABEL = "type: HOLOGRAM\ntext: [hi]\nposition: {world: world, x: 90, y: 64, z: 90}\n"
            + "attach: {to: shop, offset: {y: 2}}\n";

    @Test
    void deletingACarrierDetachesItsSavedLabels(@TempDir Path root) throws IOException {
        ObjectStore store = new ObjectStore(root, 10);
        store.put("shop", CARRIER);
        store.put("title", LABEL);
        store.putTemporary("marker", LABEL);
        store.put("zlast", LABEL);

        assertEquals(ObjectStore.Result.OK, store.delete("shop"));

        for (String name : new String[]{"title", "zlast"}) {
            assertFalse(store.get(name).config().isSet("attach"));
            assertEquals(5.0D, store.get(name).position().x());
            assertEquals(66.0D, store.get(name).position().y());
        }
        assertFalse(Files.exists(root.resolve("objects").resolve("marker.yml")));
    }
}
