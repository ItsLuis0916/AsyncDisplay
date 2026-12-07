package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WaveFourDialogTest {

    @Test
    void countdownGoesIntoTheFirstPageWhenThereArePages() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("text", List.of("old"));
        config.set("pages", List.of(List.of("Rules", "Be nice"), List.of("Page two")));
        Dialogs.showCountdown(config, "{cd}");
        assertEquals(List.of("Rules", "Be nice", "{cd}"), config.getList("pages").get(0));
        assertEquals(List.of("Page two"), config.getList("pages").get(1));
        assertEquals(List.of("old"), config.getStringList("text"));
        Dialogs.showCountdown(config, "{cd}");
        assertEquals(List.of("Rules", "Be nice", "{cd}"), config.getList("pages").get(0));
    }

    @Test
    void countdownGoesIntoAKeyedPageAndIntoPlainText() {
        YamlConfiguration paged = new YamlConfiguration();
        paged.set("pages", List.of(Map.of("text", "Single")));
        Dialogs.showCountdown(paged, "{cd}");
        assertEquals(List.of("Single", "{cd}"), ((Map<?, ?>) paged.getList("pages").get(0)).get("text"));

        YamlConfiguration plain = new YamlConfiguration();
        plain.set("text", "Hello");
        Dialogs.showCountdown(plain, "{cd}");
        assertEquals(List.of("Hello", "{cd}"), plain.getStringList("text"));
    }
}
