package com.hiroyulwk.smart_hub;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.databinding.DataBindingUtil;

import com.hiroyulwk.smart_hub.databinding.ActivityMainBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Activity 1 - User Registration & Entrance.
 * Collects and validates the student's credentials, logs every lifecycle
 * callback, then starts QuizActivity with an explicit Intent + Bundle.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    // Keys used inside the Bundle that travels between activities
    public static final String EXTRA_NAME = "extra_name";
    public static final String EXTRA_ID = "extra_id";
    public static final String EXTRA_DIFFICULTY = "extra_difficulty";

    // Letters (any language), spaces and a few name symbols, 3-60 characters
    private static final Pattern NAME_PATTERN = Pattern.compile("^[\\p{L} '.@/-]{3,60}$");
    // Public app: any ID of 3-15 letters or numbers (it is upper-cased before it is checked)
    private static final Pattern ID_PATTERN = Pattern.compile("^[A-Z0-9]{3,15}$");

    private ActivityMainBinding binding;
    private ObjectAnimator logoPulse;

    // ---------------------------------------------------------------- lifecycle (1/7)
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate: activity is being created");

        // Data Binding replaces findViewById()
        binding = DataBindingUtil.setContentView(this, R.layout.activity_main);

        setupSavedStudents();
        prefillFromIntent();

        binding.btnStart.setOnClickListener(v -> attemptStart());
        binding.etId.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptStart();
                return true;
            }
            return false;
        });
        playEntranceAnimation();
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
        Log.d(TAG, "onResume: activity is in the foreground and interactive");
        startLogoPulse();
    }

    // ---------------------------------------------------------------- lifecycle (4/7)
    @Override
    protected void onPause() {
        super.onPause();
        Log.d(TAG, "onPause: another activity is taking focus");
        stopLogoPulse();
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
    }

    // ================================================================ logic

    /**
     * The name field is an AutoCompleteTextView. It suggests the students saved by
     * StudentStore; choosing one fills the name and the ID automatically.
     */
    private void setupSavedStudents() {
        final List<String[]> saved = StudentStore.getAll(this);
        List<String> names = new ArrayList<>();
        for (String[] student : saved) {
            names.add(student[0]);
        }
        binding.etName.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, names));
        binding.etName.setThreshold(1);
        binding.etName.setDropDownBackgroundResource(R.drawable.bg_card);

        binding.etName.setOnItemClickListener((AdapterView<?> parent, View view, int position, long id) -> {
            String chosen = (String) parent.getItemAtPosition(position);
            for (String[] student : saved) {
                if (student[0].equals(chosen)) {
                    binding.etId.setText(student[1]);
                    binding.etId.setSelection(student[1].length());
                    break;
                }
            }
        });

        // Show the saved list as soon as the empty field is tapped
        View.OnClickListener showList = v -> {
            if (!names.isEmpty() && readText(binding.etName).isEmpty()) {
                binding.etName.showDropDown();
            }
        };
        binding.etName.setOnClickListener(showList);
        binding.etName.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                showList.onClick(v);
            }
        });
    }

    /** When the student taps "Restart" on the result screen we refill the form. */
    private void prefillFromIntent() {
        Bundle incoming = getIntent().getExtras();
        if (incoming == null) {
            return;
        }
        binding.etName.setText(incoming.getString(EXTRA_NAME, ""));
        binding.etId.setText(incoming.getString(EXTRA_ID, ""));
        String difficulty = incoming.getString(EXTRA_DIFFICULTY, "easy");
        if ("hard".equals(difficulty)) {
            binding.rbHard.setChecked(true);
        } else if ("medium".equals(difficulty)) {
            binding.rbMedium.setChecked(true);
        } else {
            binding.rbEasy.setChecked(true);
        }
    }

    /** Validates the form; on success sends a Bundle to QuizActivity. */
    private void attemptStart() {
        String name = readText(binding.etName);
        String studentId = readText(binding.etId).toUpperCase(Locale.ROOT);

        binding.etName.setError(null);
        binding.etId.setError(null);

        if (name.isEmpty()) {
            showFieldError(binding.etName, R.string.err_name_empty);
            return;
        }
        if (!NAME_PATTERN.matcher(name).matches()) {
            showFieldError(binding.etName, R.string.err_name_invalid);
            return;
        }
        if (studentId.isEmpty()) {
            showFieldError(binding.etId, R.string.err_id_empty);
            return;
        }
        if (!ID_PATTERN.matcher(studentId).matches()) {
            showFieldError(binding.etId, R.string.err_id_invalid);
            return;
        }

        Log.d(TAG, "attemptStart: validation passed for " + studentId);
        StudentStore.save(this, name, studentId);   // remember this student for next time

        // Bundle payload carried by an explicit Intent
        Bundle payload = new Bundle();
        payload.putString(EXTRA_NAME, name);
        payload.putString(EXTRA_ID, studentId);
        payload.putString(EXTRA_DIFFICULTY, selectedDifficulty());

        Intent intent = new Intent(MainActivity.this, QuizActivity.class);
        intent.putExtras(payload);

        Toast.makeText(this, getString(R.string.toast_welcome, name), Toast.LENGTH_SHORT).show();
        startActivity(intent);
    }

    private String readText(EditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }

    private void showFieldError(EditText field, int messageRes) {
        String message = getString(messageRes);
        field.setError(message);
        field.requestFocus();
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String selectedDifficulty() {
        int checked = binding.rgDifficulty.getCheckedRadioButtonId();
        if (checked == R.id.rbHard) {
            return "hard";
        } else if (checked == R.id.rbMedium) {
            return "medium";
        }
        return "easy";
    }

    // ================================================================ animation

    private void playEntranceAnimation() {
        binding.cardForm.setAlpha(0f);
        binding.cardForm.setTranslationY(80f);
        binding.cardForm.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(150)
                .setDuration(700)
                .start();
    }

    private void startLogoPulse() {
        if (logoPulse == null) {
            logoPulse = ObjectAnimator.ofPropertyValuesHolder(
                    binding.ivLogo,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.08f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.08f));
            logoPulse.setDuration(1300);
            logoPulse.setRepeatCount(ObjectAnimator.INFINITE);
            logoPulse.setRepeatMode(ObjectAnimator.REVERSE);
        }
        logoPulse.start();
    }

    private void stopLogoPulse() {
        if (logoPulse != null) {
            logoPulse.cancel();
        }
        binding.ivLogo.setScaleX(1f);
        binding.ivLogo.setScaleY(1f);
    }
}