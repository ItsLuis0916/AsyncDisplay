package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockDialogTest {

    @Test
    void lightColoursAreDroppedOnLightBedrockButtons() {
        Component label = BedrockDialog.readable(TextFormat.parse("<white>tp_npc <#FFFF55>(2) <#00B0FF>Shop <dark_gray>x"));
        List<String> colours = new ArrayList<>();
        collect(label, colours);
        assertTrue(colours.contains("#00b0ff"), colours::toString);
        assertTrue(colours.contains(NamedTextColor.DARK_GRAY.asHexString().toLowerCase(java.util.Locale.ROOT)));
        assertTrue(colours.stream().noneMatch(c -> c.equals("#ffffff") || c.equals("#ffff55")));
        assertEquals("tp_npc (2) Shop x", net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(label));
    }

    @Test
    void grayCountsAndPathStepsStayReadable() {
        List<String> colours = new ArrayList<>();
        collect(BedrockDialog.readable(TextFormat.parse("<white>NPC <gray>(10)")), colours);
        collect(BedrockDialog.readable(TextFormat.parse("<gray>NPC ▷ <#00B0FF>tp_shop <gray>▷ Style")), colours);
        assertTrue(colours.stream().noneMatch(c -> c.equals("#aaaaaa") || c.equals("#ffffff")), colours::toString);
        assertTrue(colours.contains("#00b0ff"), colours::toString);
    }

    @Test
    void bedrockWaitsForTheNextPageInsteadOfReopeningTheOldOne() {
        assertEquals(io.papermc.paper.registry.data.dialog.DialogBase.DialogAfterAction.WAIT_FOR_RESPONSE,
                BedrockDialog.AFTER_CLICK);
        assertEquals(io.papermc.paper.registry.data.dialog.DialogBase.DialogAfterAction.NONE, Dialogs.AFTER_CLICK);
    }

    @Test
    void percentSignsSurviveBedrockFormText() {
        Component label = BedrockDialog.text(TextFormat.parse("<gray>%player% works <b>100%</b>"));
        assertEquals("%%player%% works 100%%",
                net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(label));
    }

    private static void collect(Component node, List<String> colours) {
        if (node.color() != null) colours.add(node.color().asHexString().toLowerCase(java.util.Locale.ROOT));
        node.children().forEach(child -> collect(child, colours));
    }
}
