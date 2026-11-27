package com.hiroyulwk.smart_hub;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * Saves the students who have already used the app (name + ID) in SharedPreferences,
 * so MainActivity can suggest them in a dropdown the next time.
 * The newest student is always first and at most MAX_SAVED are kept.
 */
public final class StudentStore {

    private static final String PREFS = "hub_students";
    private static final String KEY_LIST = "list";
    private static final String SEPARATOR = "\n";    // between students
    private static final String FIELD = "|";         // between name and ID
    private static final int MAX_SAVED = 20;

    private StudentStore() {
    }

    /** Returns the saved students as {name, id} pairs, newest first. */
    public static List<String[]> getAll(Context context) {
        List<String[]> students = new ArrayList<>();
        String raw = prefs(context).getString(KEY_LIST, "");
        if (raw.isEmpty()) {
            return students;
        }
        for (String line : raw.split(SEPARATOR)) {
            int cut = line.lastIndexOf(FIELD);
            if (cut > 0) {
                students.add(new String[]{line.substring(0, cut), line.substring(cut + 1)});
            }
        }
        return students;
    }

    /** Saves (or moves to the top) one student. The same ID is never saved twice. */
    public static void save(Context context, String name, String id) {
        List<String[]> students = getAll(context);
        for (int i = students.size() - 1; i >= 0; i--) {
            if (students.get(i)[1].equalsIgnoreCase(id)) {
                students.remove(i);
            }
        }
        students.add(0, new String[]{name, id});

        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.min(students.size(), MAX_SAVED); i++) {
            if (i > 0) {
                out.append(SEPARATOR);
            }
            out.append(students.get(i)[0]).append(FIELD).append(students.get(i)[1]);
        }
        prefs(context).edit().putString(KEY_LIST, out.toString()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}