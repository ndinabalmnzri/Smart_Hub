package com.hiroyulwk.smart_hub;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.text.HtmlCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.databinding.DataBindingUtil;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.snackbar.Snackbar;
import com.hiroyulwk.smart_hub.databinding.ActivityQuizBinding;
import com.hiroyulwk.smart_hub.model.Question;
import com.hiroyulwk.smart_hub.model.QuestionRepository;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Activity 2 - Course Quiz Hub.
 * The 10 questions are written from the course website (QuestionRepository.COURSE_URL).
 * Volley calls that website to show a live "connected" badge and also fetches a few
 * bonus questions as a JSONObject. Data Binding renders each question, and
 * onSaveInstanceState() keeps the quiz alive when the phone is rotated.
 */
public class QuizActivity extends AppCompatActivity {

    private static final String TAG = "QuizActivity";
    private static final String REQUEST_TAG = "site_request";

    // Keys for onSaveInstanceState()
    private static final String STATE_SEED = "state_seed";
    private static final String STATE_INDEX = "state_index";
    private static final String STATE_SCORE = "state_score";
    private static final String STATE_STREAK = "state_streak";
    private static final String STATE_ANSWERS = "state_answers";
    private static final String STATE_WEB = "state_web";

    private static final Pattern TITLE_PATTERN =
            Pattern.compile("<title>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private ActivityQuizBinding binding;
    private RequestQueue requestQueue;
    private Button[] optionButtons;

    private final List<Question> questions = new ArrayList<>();
    private final Random random = new Random();

    private String playerName = "";
    private String studentId = "";
    private String difficulty = "easy";

    private String webJson = null;   // raw web response, kept so rotation rebuilds the same quiz
    private long seed;
    private int index = 0;
    private int score = 0;
    private int streak = 0;

    // ---------------------------------------------------------------- lifecycle (1/7)
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate: activity is being created (restored=" + (savedInstanceState != null) + ")");

        binding = DataBindingUtil.setContentView(this, R.layout.activity_quiz);

        // Put the header right under the camera / status bar on every phone
        final int side = dp(20);
        final int top = dp(10);
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            binding.quizContent.setPadding(side, bars.top + top, side, dp(20) + bars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(binding.getRoot());

        // Read the Bundle sent by MainActivity
        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            playerName = extras.getString(MainActivity.EXTRA_NAME, "");
            studentId = extras.getString(MainActivity.EXTRA_ID, "");
            difficulty = extras.getString(MainActivity.EXTRA_DIFFICULTY, "easy");
        }

        // Restore the quiz if Android destroyed the Activity (for example on rotation)
        String[] savedAnswers = null;
        if (savedInstanceState != null) {
            seed = savedInstanceState.getLong(STATE_SEED);
            index = savedInstanceState.getInt(STATE_INDEX);
            score = savedInstanceState.getInt(STATE_SCORE);
            streak = savedInstanceState.getInt(STATE_STREAK);
            savedAnswers = savedInstanceState.getStringArray(STATE_ANSWERS);
            webJson = savedInstanceState.getString(STATE_WEB);
        } else {
            seed = System.nanoTime();
        }

        questions.addAll(QuestionRepository.load(this, difficulty, seed));
        if (questions.isEmpty()) {
            Toast.makeText(this, R.string.err_no_questions, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (webJson != null) {
            try {
                applyWebBonus(QuestionRepository.parseWeb(new JSONObject(webJson), seed), true);
            } catch (org.json.JSONException e) {
                Log.e(TAG, "onCreate: saved web JSON is invalid " + e);
                webJson = null;
            }
        }
        if (savedAnswers != null) {
            for (int i = 0; i < Math.min(savedAnswers.length, questions.size()); i++) {
                questions.get(i).setUserAnswer(savedAnswers[i]);
            }
        }
        index = Math.max(0, Math.min(index, questions.size() - 1));

        binding.tvPlayer.setText(getString(R.string.greeting_fmt, playerName));
        updateChips();

        optionButtons = new Button[]{
                binding.btnOpt0, binding.btnOpt1, binding.btnOpt2, binding.btnOpt3};
        for (int i = 0; i < optionButtons.length; i++) {
            final int choice = i;
            optionButtons[i].setOnClickListener(v -> onOptionSelected(choice));
        }
        binding.btnNext.setOnClickListener(v -> onNextClicked());
        binding.btnReview.setOnClickListener(v -> QuestionRepository.openUrl(
                this, QuestionRepository.COURSE_URL + questions.get(index).getPath()));

        showQuestion();

        requestQueue = Volley.newRequestQueue(this);
        checkCourseSite();
        if (webJson == null && QuestionRepository.WEB_BONUS > 0) {
            fetchWebBonus();
        }
    }

    /** Converts dp to pixels. */
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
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
        Log.d(TAG, "onResume: quiz is interactive, question " + (index + 1));
    }

    // ---------------------------------------------------------------- lifecycle (4/7)
    @Override
    protected void onPause() {
        super.onPause();
        Log.d(TAG, "onPause: quiz is losing focus, score so far = " + score);
    }

    // ---------------------------------------------------------------- lifecycle (5/7)
    @Override
    protected void onStop() {
        super.onStop();
        Log.d(TAG, "onStop: quiz is no longer visible");
    }

    // ---------------------------------------------------------------- lifecycle (6/7)
    @Override
    protected void onRestart() {
        super.onRestart();
        Log.d(TAG, "onRestart: quiz is coming back to the foreground");
    }

    // ---------------------------------------------------------------- lifecycle (7/7)
    @Override
    protected void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "onDestroy: cancelling pending network requests");
        if (requestQueue != null) {
            requestQueue.cancelAll(REQUEST_TAG);
        }
    }

    // ---------------------------------------------------------------- state saving
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        Log.d(TAG, "onSaveInstanceState: saving index=" + index + ", score=" + score);
        outState.putLong(STATE_SEED, seed);
        outState.putInt(STATE_INDEX, index);
        outState.putInt(STATE_SCORE, score);
        outState.putInt(STATE_STREAK, streak);

        String[] answers = new String[questions.size()];
        for (int i = 0; i < answers.length; i++) {
            answers[i] = questions.get(i).getUserAnswer();
        }
        outState.putStringArray(STATE_ANSWERS, answers);
        outState.putString(STATE_WEB, webJson);
    }

    // ================================================================ networking (Volley)

    /** Calls the course website with Volley and shows the result in the badge. */
    private void checkCourseSite() {
        binding.tvSource.setText(R.string.source_checking);
        Log.d(TAG, "checkCourseSite: GET " + QuestionRepository.COURSE_URL);

        StringRequest request = new StringRequest(
                Request.Method.GET, QuestionRepository.COURSE_URL,
                this::onSiteResponse,
                error -> {
                    Log.e(TAG, "checkCourseSite: " + error);
                    if (!isFinishing() && !isDestroyed()) {
                        binding.tvSource.setText(R.string.source_offline);
                    }
                });
        request.setTag(REQUEST_TAG);
        request.setRetryPolicy(new DefaultRetryPolicy(8_000, 1, 1.0f));
        requestQueue.add(request);
    }

    /** Volley GET that returns a JSONObject with extra questions (Open Trivia DB). */
    private void fetchWebBonus() {
        String url = QuestionRepository.webBonusUrl(difficulty);
        Log.d(TAG, "fetchWebBonus: GET " + url);

        JsonObjectRequest request = new JsonObjectRequest(Request.Method.GET, url, null,
                response -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    List<Question> extra = QuestionRepository.parseWeb(response, seed);
                    if (applyWebBonus(extra, false)) {
                        webJson = response.toString();
                    }
                },
                error -> Log.e(TAG, "fetchWebBonus: " + error));
        request.setTag(REQUEST_TAG);
        request.setRetryPolicy(new DefaultRetryPolicy(8_000, 1, 1.0f));
        requestQueue.add(request);
    }

    /**
     * Swaps the LAST questions for the web ones. This is skipped when the student
     * has already reached those positions, so a question is never changed on screen.
     */
    private boolean applyWebBonus(List<Question> extra, boolean restoring) {
        int n = Math.min(extra.size(), QuestionRepository.WEB_BONUS);
        n = Math.min(n, questions.size() / 2);
        if (n == 0) {
            return false;
        }
        int first = questions.size() - n;
        if (!restoring && index >= first) {
            Log.d(TAG, "applyWebBonus: too late, student is already at question " + (index + 1));
            return false;
        }
        for (int i = 0; i < n; i++) {
            questions.set(first + i, extra.get(i));
        }
        Log.d(TAG, "applyWebBonus: replaced the last " + n + " questions with web questions");
        return true;
    }

    private void onSiteResponse(String html) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Matcher matcher = TITLE_PATTERN.matcher(html);
        if (matcher.find()) {
            String title = HtmlCompat.fromHtml(matcher.group(1),
                    HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim();
            binding.tvSource.setText(getString(R.string.source_live, title));
        } else {
            binding.tvSource.setText(R.string.source_live_generic);
        }
    }

    // ================================================================ showing questions

    private void showQuestion() {
        Question current = questions.get(index);

        // Data Binding pushes the model into the layout
        binding.setQ(current);
        binding.setProgressLabel(getString(R.string.progress_fmt, index + 1, questions.size()));
        binding.executePendingBindings();

        binding.pbQuiz.setMax(questions.size());
        binding.pbQuiz.setProgress(index, true);

        for (Button button : optionButtons) {
            button.setBackgroundResource(R.drawable.bg_option);
        }
        binding.feedbackRow.setVisibility(View.INVISIBLE);
        binding.cardNote.setVisibility(View.INVISIBLE);
        binding.btnReview.setVisibility(View.INVISIBLE);
        binding.btnNext.setVisibility(View.INVISIBLE);

        binding.cardQuestion.setAlpha(0f);
        binding.cardQuestion.animate().alpha(1f).setDuration(350).start();

        // Already answered (we are restoring after a rotation)? Show the result again.
        if (current.getUserAnswer() != null) {
            renderAnswer(current, current.getOptions().indexOf(current.getUserAnswer()), false);
        }
    }

    // ================================================================ answer handling

    private void onOptionSelected(int choice) {
        Question current = questions.get(index);
        if (current.getUserAnswer() != null) {
            return; // already answered
        }
        current.setUserAnswer(current.getOptions().get(choice));

        boolean isCorrect = current.isCorrect();
        if (isCorrect) {
            score++;
            streak++;
        } else {
            streak = 0;
        }
        updateChips();
        Log.d(TAG, "onOptionSelected: correct=" + isCorrect + " score=" + score);

        renderAnswer(current, choice, true);

        // Snackbar popup
        Snackbar snackbar = Snackbar.make(binding.getRoot(),
                isCorrect ? R.string.snack_correct : R.string.snack_wrong,
                Snackbar.LENGTH_SHORT);
        snackbar.setBackgroundTint(ContextCompat.getColor(this,
                isCorrect ? R.color.correct_bg : R.color.wrong_bg));
        snackbar.setTextColor(ContextCompat.getColor(this,
                isCorrect ? R.color.correct : R.color.wrong));
        snackbar.show();

        // Toast popup for streak milestones
        if (streak >= 3 && streak % 3 == 0) {
            Toast.makeText(this, getString(R.string.toast_streak, streak),
                    Toast.LENGTH_SHORT).show();
        }
    }

    /** Colours the options, shows the tick/cross ImageView and reveals Review + Next. */
    private void renderAnswer(Question current, int choice, boolean animate) {
        boolean isCorrect = current.isCorrect();

        for (int i = 0; i < optionButtons.length; i++) {
            String option = current.getOptions().get(i);
            if (option.equals(current.getCorrectAnswer())) {
                optionButtons[i].setBackgroundResource(R.drawable.bg_option_correct);
            } else if (i == choice) {
                optionButtons[i].setBackgroundResource(R.drawable.bg_option_wrong);
            }
        }

        binding.ivFeedback.setImageResource(isCorrect ? R.drawable.ic_correct : R.drawable.ic_wrong);
        if (isCorrect) {
            String[] praise = getResources().getStringArray(R.array.praise);
            binding.tvFeedback.setText(praise[random.nextInt(praise.length)]);
            binding.tvFeedback.setTextColor(ContextCompat.getColor(this, R.color.correct));
        } else {
            binding.tvFeedback.setText(
                    getString(R.string.feedback_wrong, current.getCorrectAnswer()));
            binding.tvFeedback.setTextColor(ContextCompat.getColor(this, R.color.wrong));
        }

        // Short study note: shown for BOTH correct and wrong answers
        binding.tvNote.setText(current.getNote());
        binding.cardNote.setVisibility(View.VISIBLE);
        binding.feedbackRow.setVisibility(View.VISIBLE);
        binding.btnReview.setVisibility(View.VISIBLE);
        if (animate) {
            binding.feedbackRow.setScaleX(0.85f);
            binding.feedbackRow.setScaleY(0.85f);
            binding.feedbackRow.setAlpha(0f);
            binding.cardNote.setAlpha(0f);
            binding.cardNote.animate().alpha(1f).setStartDelay(150).setDuration(300).start();
            binding.feedbackRow.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(250).start();
        }

        binding.btnNext.setText(index == questions.size() - 1
                ? R.string.btn_finish : R.string.btn_next);
        binding.btnNext.setVisibility(View.VISIBLE);
    }

    private void onNextClicked() {
        if (index < questions.size() - 1) {
            index++;
            showQuestion();
        } else {
            finishQuiz();
        }
    }

    private void updateChips() {
        binding.tvScore.setText(getString(R.string.score_chip, score));
        binding.tvStreak.setText(getString(R.string.streak_chip, streak));
    }

    // ================================================================ navigation

    /** Packs the whole assessment into a Bundle and opens ResultActivity. */
    private void finishQuiz() {
        QuestionRepository.markSeen(this, difficulty, questions);   // next round = new questions
        int total = questions.size();
        String[] chapters = new String[total];
        String[] paths = new String[total];
        String[] questionTexts = new String[total];
        String[] userAnswers = new String[total];
        String[] correctAnswers = new String[total];
        for (int i = 0; i < total; i++) {
            Question q = questions.get(i);
            chapters[i] = q.getCategory();
            paths[i] = q.getPath();
            questionTexts[i] = q.getText();
            userAnswers[i] = q.getUserAnswer();
            correctAnswers[i] = q.getCorrectAnswer();
        }

        Bundle payload = new Bundle();
        payload.putString(MainActivity.EXTRA_NAME, playerName);
        payload.putString(MainActivity.EXTRA_ID, studentId);
        payload.putString(MainActivity.EXTRA_DIFFICULTY, difficulty);
        payload.putInt(ResultActivity.EXTRA_SCORE, score);
        payload.putInt(ResultActivity.EXTRA_TOTAL, total);
        payload.putStringArray(ResultActivity.EXTRA_CHAPTERS, chapters);
        payload.putStringArray(ResultActivity.EXTRA_PATHS, paths);
        payload.putStringArray(ResultActivity.EXTRA_QUESTIONS, questionTexts);
        payload.putStringArray(ResultActivity.EXTRA_USER_ANSWERS, userAnswers);
        payload.putStringArray(ResultActivity.EXTRA_CORRECT_ANSWERS, correctAnswers);

        Intent intent = new Intent(QuizActivity.this, ResultActivity.class);
        intent.putExtras(payload);
        startActivity(intent);
        finish();
    }
}