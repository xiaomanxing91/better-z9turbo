package com.iqoo.iostheme;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/** SystemUI can read the two display labels only. No generic preference access. */
public final class SimLabelProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://com.iqoo.iostheme.simlabels/current");

    static SimLabels from(android.content.SharedPreferences prefs) {
        return SimLabels.of(prefs.getBoolean(SimLabelEditor.ENABLED, false),
                prefs.getString("slot0", ""), prefs.getString("slot1", ""));
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String where, String[] args, String order) {
        if (!URI.equals(uri)) return null;
        SimLabels labels = from(SimLabelEditor.preferences(getContext()));
        MatrixCursor result = new MatrixCursor(new String[]{"slot0", "slot1"}, 1);
        result.addRow(new Object[]{labels.first(), labels.second()});
        return result;
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
