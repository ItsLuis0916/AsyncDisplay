package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.util.TextFormat;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.body.ItemDialogBody;
import io.papermc.paper.registry.data.dialog.body.PlainMessageDialogBody;
import io.papermc.paper.registry.data.dialog.input.BooleanDialogInput;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.NumberRangeDialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.format.TextColor;

import java.util.List;

final class BedrockDialog {

    private static final double LIGHT = 150.0D;
    private static final TextReplacementConfig PERCENT =
            TextReplacementConfig.builder().matchLiteral("%").replacement("%%").build();
    static final DialogBase.DialogAfterAction AFTER_CLICK = DialogBase.DialogAfterAction.WAIT_FOR_RESPONSE;

    private BedrockDialog() {}

    static Component text(Component component) {
        return component == null ? null : TextFormat.withoutObjects(component).replaceText(PERCENT);
    }

    static List<DialogBody> body(List<DialogBody> body) {
        return body.stream().map(BedrockDialog::body).toList();
    }

    static List<DialogInput> inputs(List<DialogInput> inputs) {
        return inputs.stream().map(BedrockDialog::input).toList();
    }

    static List<ActionButton> buttons(List<ActionButton> buttons) {
        return buttons.stream().map(BedrockDialog::button).toList();
    }

    static ActionButton button(ActionButton button) {
        return ActionButton.create(readable(text(button.label())), text(button.tooltip()), button.width(),
                button.action());
    }

    static Component readable(Component node) {
        TextColor color = node.color();
        Component out = color != null && light(color) ? node.color(null) : node;
        if (out.children().isEmpty()) return out;
        return out.children(out.children().stream().map(BedrockDialog::readable).toList());
    }

    private static boolean light(TextColor color) {
        return 0.2126D * color.red() + 0.7152D * color.green() + 0.0722D * color.blue() > LIGHT;
    }

    private static DialogBody body(DialogBody body) {
        if (body instanceof PlainMessageDialogBody plain) return plain(plain);
        if (body instanceof ItemDialogBody item) {
            return DialogBody.item(item.item(), item.description() == null ? null : plain(item.description()),
                    item.showDecorations(), item.showTooltip(), item.width(), item.height());
        }
        return body;
    }

    private static PlainMessageDialogBody plain(PlainMessageDialogBody plain) {
        return DialogBody.plainMessage(text(plain.contents()), plain.width());
    }

    private static DialogInput input(DialogInput input) {
        return switch (input) {
            case TextDialogInput text -> DialogInput.text(text.key(), text.width(), text(text.label()),
                    text.labelVisible(), text.initial(), text.maxLength(), text.multiline());
            case BooleanDialogInput bool -> DialogInput.bool(bool.key(), text(bool.label()), bool.initial(),
                    bool.onTrue(), bool.onFalse());
            case NumberRangeDialogInput range -> DialogInput.numberRange(range.key(), range.width(),
                    text(range.label()), range.labelFormat(), range.start(), range.end(), range.initial(), range.step());
            case SingleOptionDialogInput option -> DialogInput.singleOption(option.key(), option.width(),
                    option.entries().stream().map(entry -> SingleOptionDialogInput.OptionEntry.create(entry.id(),
                            text(entry.display()), entry.initial())).toList(),
                    text(option.label()), option.labelVisible());
            default -> input;
        };
    }
}
