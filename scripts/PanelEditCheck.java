package com.iqoo.iostheme;

public final class PanelEditCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        PanelEdit edit = new PanelEdit();
        check(!edit.live(true, false), "unbound editor grid");
        for (int delay : new int[]{0, 1, 12, 60}) {
            edit.changed(true);
            for (boolean gridFlag : new boolean[]{false, true, false}) {
                check(!edit.live(gridFlag, true), "candidate update styled a preview");
                check(!edit.ready(true, false), "restored before exit");
            }
            edit.changed(false);
            for (int i=0; i<delay; i++) {
                check(!edit.ready(true, true) && !edit.live(false, true), "visible editor lost labels");
            }
            check(!edit.ready(false, false), "panel hidden");
            check(edit.ready(true, false), "missed first visible frame");
            check(edit.ready(true, false), "lost retry while waiting for grid");
            edit.restored();
            check(edit.live(true, false) && edit.live(false, false), "stale or replaced grid");
            check(!edit.pending(), "repeat invalidation");
        }
        edit.changed(true); edit.changed(false); edit.changed(true);
        check(!edit.ready(true,false) && !edit.live(false,false), "late restore after re-entry");
        System.out.println("PASS: edit flags, delayed exit, panel reopen, grid replacement and re-entry");
    }
}
