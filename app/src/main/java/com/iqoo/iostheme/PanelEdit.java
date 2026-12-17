package com.iqoo.iostheme;

/** The editor's logical close precedes its last visible frame. */
final class PanelEdit {
    private boolean editing, pending, observed;

    void changed(boolean open) {
        observed = true;
        editing = open;
        pending = !open;
    }

    boolean editing() { return editing; }
    boolean pending() { return pending; }
    boolean live(boolean gridEditing, boolean editorVisible) {
        return !editing && !editorVisible && (observed || !gridEditing);
    }

    boolean ready(boolean panelShown, boolean editorVisible) {
        return pending && panelShown && !editorVisible;
    }

    void restored() { pending = false; }
}
