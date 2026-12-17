package com.iqoo.iostheme;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;

/** Resolve the installed OriginOS artwork without packaging a copy in the module. */
final class NativeTileIcons {
    private static final String PLUGIN = "com.vivo.systemuiplugin";

    static Drawable load(Context context, String spec, boolean active) {
        if (!ControlSymbol.nativeIcon(spec)) return null;
        String state = active ? "on" : "off";
        String[] names = "monster_mode".equals(spec)
                ? new String[]{"vivo_super_qs_monster_" + state + "_blue_green", "vivo_quick_settings_monster_" + state}
                : new String[]{"vivo_qs_super_direct_charge_tile_" + state, "vivo_qs_direct_charge_tile_" + state};
        Resources local = context.getResources();
        Drawable image = find(local, names);
        if (image != null) return image;
        try {
            return find(context.getPackageManager().getResourcesForApplication(PLUGIN), names);
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) { return null; }
    }

    private static Drawable find(Resources res, String[] names) {
        for (String name : names) try {
            int id = res.getIdentifier(name, "drawable", PLUGIN);
            if (id != 0) return res.getDrawable(id, null).mutate();
        } catch (RuntimeException ignored) { }
        return null;
    }
}
