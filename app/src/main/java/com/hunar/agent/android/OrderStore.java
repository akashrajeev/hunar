package com.hunar.agent.android;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.hunar.agent.core.Hashing;
import com.hunar.agent.core.OrderRoutine;

import java.util.ArrayList;
import java.util.List;

/** App-private, durable order book and the approved parameterized formats used to fill it. */
final class OrderStore extends SQLiteOpenHelper {
    static final class Format {
        final long version;
        final OrderRoutine.Template template;
        Format(long version, OrderRoutine.Template template) { this.version = version; this.template = template; }
    }

    static final class Entry {
        long id;
        OrderRoutine.Fields fields;
        String path;
        long elapsedMs;
        long version;
        boolean alreadySaved;
    }

    OrderStore(Context context) { super(context.getApplicationContext(), "order-desk.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE formats (id INTEGER PRIMARY KEY AUTOINCREMENT, template TEXT NOT NULL UNIQUE)");
        db.execSQL("CREATE TABLE orders (id INTEGER PRIMARY KEY AUTOINCREMENT, fingerprint TEXT NOT NULL UNIQUE, "
                + "fields TEXT NOT NULL, path TEXT NOT NULL, elapsed_ms INTEGER NOT NULL, version INTEGER NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) { }

    List<Format> formats() {
        List<Format> out = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery("SELECT id,template FROM formats ORDER BY id", null)) {
            while (cursor.moveToNext()) {
                OrderRoutine.Template template = OrderRoutine.Template.fromJson(cursor.getString(1));
                if (template != null) out.add(new Format(cursor.getLong(0), template));
            }
        }
        return out;
    }

    List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery("SELECT id,fields,path,elapsed_ms,version FROM orders ORDER BY id DESC", null)) {
            while (cursor.moveToNext()) out.add(entry(cursor));
        }
        return out;
    }

    private Entry entry(Cursor cursor) {
        Entry entry = new Entry();
        entry.id = cursor.getLong(0);
        entry.fields = OrderRoutine.Fields.fromJson(cursor.getString(1));
        entry.path = cursor.getString(2);
        entry.elapsedMs = cursor.getLong(3);
        entry.version = cursor.getLong(4);
        return entry;
    }

    Entry save(String message, OrderRoutine.Fields fields, OrderRoutine.Template template, long matchedVersion,
               String path, long elapsedMs) {
        SQLiteDatabase db = getWritableDatabase();
        String fingerprint = Hashing.sha256(OrderRoutine.normalize(message));
        db.beginTransaction();
        try {
            try (Cursor existing = db.rawQuery("SELECT id,fields,path,elapsed_ms,version FROM orders WHERE fingerprint=?",
                    new String[]{fingerprint})) {
                if (existing.moveToFirst()) {
                    Entry entry = entry(existing);
                    entry.alreadySaved = true;
                    db.setTransactionSuccessful();
                    return entry;
                }
            }
            long version = matchedVersion;
            if (template != null) {
                ContentValues format = new ContentValues();
                format.put("template", template.json());
                db.insertWithOnConflict("formats", null, format, SQLiteDatabase.CONFLICT_IGNORE);
                try (Cursor saved = db.rawQuery("SELECT id FROM formats WHERE template=?", new String[]{template.json()})) {
                    if (!saved.moveToFirst()) throw new IllegalStateException("Could not save the order format");
                    version = saved.getLong(0);
                }
            }
            ContentValues order = new ContentValues();
            order.put("fingerprint", fingerprint);
            order.put("fields", fields.json());
            order.put("path", path);
            order.put("elapsed_ms", elapsedMs);
            order.put("version", version);
            Entry saved = new Entry();
            saved.id = db.insertOrThrow("orders", null, order);
            saved.fields = fields;
            saved.path = path;
            saved.elapsedMs = elapsedMs;
            saved.version = version;
            db.setTransactionSuccessful();
            return saved;
        } finally {
            db.endTransaction();
        }
    }
}
