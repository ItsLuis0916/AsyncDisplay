package dev.luis.asyncDisplay.menu;

import java.util.ArrayDeque;
import java.util.Deque;

public final class MenuNavigator {

    static final int DEPTH = 16;

    private final Deque<String> history = new ArrayDeque<>();
    private String page;

    public MenuNavigator(String start) {
        this.page = start;
    }

    public String page() {
        return page;
    }

    public boolean canBack() {
        return !history.isEmpty();
    }

    public boolean open(String target, MenuSpec spec) {
        if (target == null || !spec.has(target) || target.equalsIgnoreCase(page)) return false;
        history.push(page);
        while (history.size() > DEPTH) history.removeLast();
        page = spec.page(target).name();
        return true;
    }

    public boolean back() {
        if (history.isEmpty()) return false;
        page = history.pop();
        return true;
    }

    public void reset(String start) {
        history.clear();
        page = start;
    }

    public boolean validate(MenuSpec spec) {
        history.removeIf(name -> !spec.has(name));
        if (spec.has(page)) return false;
        reset(spec.start());
        return true;
    }
}
