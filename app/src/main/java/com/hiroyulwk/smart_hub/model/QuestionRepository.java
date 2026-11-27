package com.hiroyulwk.smart_hub.model;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

import com.hiroyulwk.smart_hub.R;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Loads the question bank (res/raw/course_questions.json). Every question is
 * written from the SPG 0562 course website, which is the link below.
 */
public final class QuestionRepository {

    /** The link the questions are based on. Change it here if the site moves. */
    public static final String COURSE_URL = "https://androidprogramming.qayyumri.xyz";

    public static final int QUIZ_SIZE = 10;

    /** How many of the 10 questions are swapped for fresh web questions (0 turns it off). */
    public static final int WEB_BONUS = 3;

    private static final String PREFS = "hub_history";

    private static final String TAG = "QuestionRepository";

    private QuestionRepository() {
    }

    /**
     * Returns up to 10 questions of the chosen difficulty.
     * Questions the student has NOT seen yet come first, so replaying the same level
     * gives different questions. When every question was seen, the cycle starts again.
     * The same seed (and history) always gives the same quiz, which lets QuizActivity
     * rebuild it after a screen rotation.
     */
    public static List<Question> load(Context context, String difficulty, long seed) {
        List<Question> pool = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(readRaw(context, R.raw.course_questions));
            JSONArray items = root.getJSONArray("questions");

            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                if (!difficulty.equals(item.getString("difficulty"))) {
                    continue;
                }

                String correct = item.getString("correct");
                List<String> options = new ArrayList<>();
                options.add(correct);
                JSONArray wrong = item.getJSONArray("wrong");
                for (int j = 0; j < wrong.length(); j++) {
                    options.add(wrong.getString(j));
                }
                Collections.shuffle(options, new Random(seed + i));

                pool.add(new Question(
                        item.getString("chapter"),
                        item.getString("question"),
                        correct,
                        options,
                        item.getString("path"),
                        item.optString("note", "")));
            }
        } catch (IOException | JSONException e) {
            Log.e(TAG, "load: could not read the question bank", e);
        }

        Collections.shuffle(pool, new Random(seed));

        // Unseen questions first, then (only if needed) the ones already played
        Set<String> seen = getSeen(context, difficulty);
        List<Question> fresh = new ArrayList<>();
        List<Question> played = new ArrayList<>();
        for (Question q : pool) {
            (seen.contains(q.getText()) ? played : fresh).add(q);
        }
        fresh.addAll(played);
        Log.d(TAG, "load: " + difficulty + " pool=" + pool.size() + ", already seen=" + played.size());
        return new ArrayList<>(fresh.subList(0, Math.min(QUIZ_SIZE, fresh.size())));
    }

    /** Remembers which questions were played, so the next round uses different ones. */
    public static void markSeen(Context context, String difficulty, List<Question> played) {
        Set<String> seen = getSeen(context, difficulty);
        for (Question q : played) {
            if (!q.getPath().isEmpty()) {          // web bonus questions have no course path
                seen.add(q.getText());
            }
        }
        // Every question of this level was played: start a new cycle
        if (seen.size() >= countLevel(context, difficulty)) {
            seen.clear();
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet("seen_" + difficulty, seen).apply();
    }

    private static Set<String> getSeen(Context context, String difficulty) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        // Copy: the set returned by SharedPreferences must never be modified
        return new HashSet<>(prefs.getStringSet("seen_" + difficulty, new HashSet<>()));
    }

    private static int countLevel(Context context, String difficulty) {
        int count = 0;
        try {
            JSONArray items = new JSONObject(readRaw(context, R.raw.course_questions))
                    .getJSONArray("questions");
            for (int i = 0; i < items.length(); i++) {
                if (difficulty.equals(items.getJSONObject(i).getString("difficulty"))) {
                    count++;
                }
            }
        } catch (IOException | JSONException e) {
            Log.e(TAG, "countLevel: " + e);
        }
        return count;
    }

    // ================================================================ web bonus (Volley)

    /** GET url for Open Trivia DB (category 18 = Computers), asked for by Volley. */
    public static String webBonusUrl(String difficulty) {
        return "https://opentdb.com/api.php?amount=" + WEB_BONUS
                + "&category=18&type=multiple&encode=url3986&difficulty=" + difficulty;
    }

    /** Parses the JSONObject returned by the API: {"results":[ {...}, {...} ]}. */
    public static List<Question> parseWeb(JSONObject response, long seed) {
        List<Question> list = new ArrayList<>();
        try {
            JSONArray results = response.getJSONArray("results");
            for (int i = 0; i < results.length(); i++) {
                JSONObject item = results.getJSONObject(i);
                String correct = Uri.decode(item.getString("correct_answer"));
                List<String> options = new ArrayList<>();
                options.add(correct);
                JSONArray wrong = item.getJSONArray("incorrect_answers");
                for (int j = 0; j < wrong.length(); j++) {
                    options.add(Uri.decode(wrong.getString(j)));
                }
                if (options.size() != 4) {
                    continue;
                }
                Collections.shuffle(options, new Random(seed + 100 + i));
                list.add(new Question(
                        "🌐 Web bonus · Computers",
                        Uri.decode(item.getString("question")),
                        correct,
                        options,
                        "",
                        "Bonus question from Open Trivia DB (Computers). Use the link to revise on the course site."));
            }
        } catch (JSONException e) {
            Log.e(TAG, "parseWeb: bad JSON " + e);
        }
        return list;
    }

    private static String readRaw(Context context, int resId) throws IOException {
        try (InputStream in = context.getResources().openRawResource(resId);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toString("UTF-8");
        }
    }

    /** Opens a web page with an implicit Intent (ACTION_VIEW). */
    public static void openUrl(Context context, String url) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, R.string.err_no_browser, Toast.LENGTH_SHORT).show();
        }
    }
}