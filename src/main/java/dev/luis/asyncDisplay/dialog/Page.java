package dev.luis.asyncDisplay.dialog;

import java.util.Objects;

public record Page(String object, String form, String path, boolean item, int index, Page parent) {

    public static final String HOME = "@home";
    public static final String LIST = "@list";
    public static final String SEARCH = "@search";
    public static final String CREATE = "@create";
    public static final String DELETE = "@delete";
    public static final String EDITOR = "@editor";
    public static final String TEMPLATES = "@templates";
    public static final String SAVE_TEMPLATE = "@savetemplate";
    public static final String DELETE_TEMPLATE = "@deletetemplate";
    public static final String LINES = "@lines";
    public static final String VERSIONS = "@versions";
    public static final String COPY = "@copy";
    public static final String EMOTES = "@emotes";
    public static final String EMOTE_GROUP = "@emotegroup";
    public static final String REACTION_ADD = "@reactionadd";
    public static final String COUNTDOWN = "@countdown";
    public static final String AUTO_HINT = "@autohint";
    public static final String COUNTDOWN_EDIT = "@countdownedit";
    public static final String SHOWS = "@shows";
    public static final String SOUNDS = "@sounds";
    public static final String SOUND_GROUP = "@soundgroup";
    public static final String TOUR = "@tour";
    public static final String TOUR_STATION = "@tourstation";
    public static final String TOUR_EXTRA = "@tourextra";
    public static final String TOUR_OBJECT = "@tour";

    public static boolean pinsSave(int inputs, int buttons) {
        return inputs > 0 && buttons == 1;
    }

    public static Page home() {
        return new Page(null, HOME, "", false, 0, null);
    }

    public static Page list(int index) {
        return new Page(null, LIST, "", false, index, null);
    }

    public static Page of(String object, String form) {
        return new Page(object, form, "", false, 0, null);
    }

    public static Page push(Page current, Page next) {
        for (Page seen = current; seen != null; seen = seen.parent) {
            if (Objects.equals(seen.object, next.object) && seen.form.equals(next.form) && seen.path.equals(next.path)) {
                return next.under(seen.parent);
            }
        }
        return next.under(current);
    }

    public Page at(int page) {
        return new Page(object, form, path, item, page, parent);
    }

    public Page without(String name) {
        Page rest = parent == null ? null : parent.without(name);
        return name.equals(object) ? rest : under(rest);
    }

    private Page under(Page above) {
        return new Page(object, form, path, item, index, above);
    }
}
