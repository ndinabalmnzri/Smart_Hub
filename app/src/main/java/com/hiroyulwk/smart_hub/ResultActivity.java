package com.hiroyulwk.smart_hub;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;
import androidx.databinding.DataBindingUtil;

import com.hiroyulwk.smart_hub.databinding.ActivityResultBinding;
import com.hiroyulwk.smart_hub.databinding.ItemResultBinding;
import com.hiroyulwk.smart_hub.model.Question;
import com.hiroyulwk.smart_hub.model.QuestionRepository;

import java.util.ArrayList;

/**
 * Activity 3 - Performance Analytics & Breakdown.
 * Calculates the percentage score, lists every answer in a scrollable view,
 * lets the student open the matching course page and restart the assessment.
 */
public class ResultActivity extends AppCompatActivity {

    private static final String TAG = "ResultActivity";

    public static final String EXTRA_SCORE = "extra_score";
    public static final String EXTRA_TOTAL = "extra_total";
    public static final String EXTRA_CHAPTERS = "extra_chapters";
    public static final String EXTRA_PATHS = "extra_paths";
    public static final String EXTRA_QUESTIONS = "extra_questions";
    public static final String EXTRA_USER_ANSWERS = "extra_user_answers";
    public static final String EXTRA_CORRECT_ANSWERS = "extra_correct_answers";

    private ActivityResultBinding binding;
    private ValueAnimator counter;

    private String playerName = "";
    private String studentId = "";
    private String difficulty = "easy";

    // ---------------------------------------------------------------- lifecycle (1/7)
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate: activity is being created");

        binding = DataBindingUtil.setContentView(this, R.layout.activity_result);

        Bundle extras = getIntent().getExtras();
        if (extras == null) {
            extras = new Bundle();
        }
        playerName = extras.getString(MainActivity.EXTRA_NAME, "");
        studentId = extras.getString(MainActivity.EXTRA_ID, "");
        difficulty = extras.getString(MainActivity.EXTRA_DIFFICULTY, "easy");

        int score = extras.getInt(EXTRA_SCORE, 0);
        int total = extras.getInt(EXTRA_TOTAL, 0);
        String[] chapters = orEmpty(extras.getStringArray(EXTRA_CHAPTERS));
        String[] paths = orEmpty(extras.getStringArray(EXTRA_PATHS));
        String[] questions = orEmpty(extras.getStringArray(EXTRA_QUESTIONS));
        String[] userAnswers = orEmpty(extras.getStringArray(EXTRA_USER_ANSWERS));
        String[] correctAnswers = orEmpty(extras.getStringArray(EXTRA_CORRECT_ANSWERS));

        // Percentage calculation (guarding against division by zero)
        int percentage = total == 0 ? 0 : Math.round(score * 100f / total);
        int wrong = total - score;
        Log.d(TAG, "onCreate: score=" + score + "/" + total + " = " + percentage + "%");

        binding.tvPlayer.setText(getString(R.string.student_line, playerName, studentId));
        binding.tvGrade.setText(gradeFor(percentage));
        binding.tvScoreLine.setText(getString(R.string.score_line, score, total));
        binding.tvCorrectChip.setText(getString(R.string.chip_correct, score));
        binding.tvWrongChip.setText(getString(R.string.chip_wrong, wrong));
        binding.pbResult.setMax(100);

        animatePercentage(percentage);
        buildBreakdown(chapters, paths, questions, userAnswers, correctAnswers);

        binding.btnCourse.setOnClickListener(
                v -> QuestionRepository.openUrl(this, QuestionRepository.COURSE_URL));
        binding.btnRestart.setOnClickListener(v -> restartAssessment());
    }

    // ---------------------------------------------------------------- lifecycle (2/7)
    @Override
    protected void onStart() {
        super.onStart();
        Log.d(TAG, "onStart: activity is becoming visible");
    }

    // ---------------------------------------------------------------- lifecycle (3/7)
    @Override
    protected void onResume() {
        super.onResume();
        Log.d(TAG, "onResume: results are on screen");
    }

    // ---------------------------------------------------------------- lifecycle (4/7)
    @Override
    protected void onPause() {
        super.onPause();
        Log.d(TAG, "onPause: activity is losing focus");
    }

    // ---------------------------------------------------------------- lifecycle (5/7)
    @Override
    protected void onStop() {
        super.onStop();
        Log.d(TAG, "onStop: activity is no longer visible");
    }

    // ---------------------------------------------------------------- lifecycle (6/7)
    @Override
    protected void onRestart() {
        super.onRestart();
        Log.d(TAG, "onRestart: activity is coming back after being stopped");
    }

    // ---------------------------------------------------------------- lifecycle (7/7)
    @Override
    protected void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "onDestroy: activity is being destroyed");
        if (counter != null) {
            counter.cancel();
        }
    }

    // ================================================================ logic

    private String[] orEmpty(String[] array) {
        return array == null ? new String[0] : array;
    }

    private String gradeFor(int percentage) {
        if (percentage >= 90) {
            return getString(R.string.grade_outstanding);
        } else if (percentage >= 70) {
            return getString(R.string.grade_great);
        } else if (percentage >= 50) {
            return getString(R.string.grade_good);
        }
        return getString(R.string.grade_keep);
    }

    /** Counts the big percentage number (and progress bar) up from 0. */
    private void animatePercentage(int target) {
        counter = ValueAnimator.ofInt(0, target);
        counter.setDuration(1200);
        counter.addUpdateListener(animation -> {
            int value = (int) animation.getAnimatedValue();
            binding.tvPercent.setText(getString(R.string.percent_fmt, value));
            binding.pbResult.setProgress(value);
        });
        counter.start();
    }

    /** Inflates one Data Binding row per question; tapping a row opens its course page. */
    private void buildBreakdown(String[] chapters, String[] paths, String[] questions,
                                String[] userAnswers, String[] correctAnswers) {
        int rows = Math.min(Math.min(chapters.length, paths.length),
                Math.min(questions.length, Math.min(userAnswers.length, correctAnswers.length)));
        for (int i = 0; i < rows; i++) {
            Question row = new Question(chapters[i], questions[i], correctAnswers[i],
                    new ArrayList<>(), paths[i]);
            row.setUserAnswer(userAnswers[i]);

            ItemResultBinding item =
                    ItemResultBinding.inflate(getLayoutInflater(), binding.llBreakdown, false);
            item.setRow(row);
            item.setNumber(i + 1);

            final String url = QuestionRepository.COURSE_URL + paths[i];
            item.getRoot().setOnClickListener(v -> QuestionRepository.openUrl(this, url));

            binding.llBreakdown.addView(item.getRoot());
        }
    }

    /** Back to MainActivity with the form pre-filled so a new attempt is one tap away. */
    private void restartAssessment() {
        Bundle payload = new Bundle();
        payload.putString(MainActivity.EXTRA_NAME, playerName);
        payload.putString(MainActivity.EXTRA_ID, studentId);
        payload.putString(MainActivity.EXTRA_DIFFICULTY, difficulty);

        Intent intent = new Intent(ResultActivity.this, MainActivity.class);
        intent.putExtras(payload);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }
}