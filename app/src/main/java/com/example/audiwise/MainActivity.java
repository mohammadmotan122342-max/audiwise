package com.example.audiwise;

import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.animation.CycleInterpolator;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    // --- DATA CLASS ---
    public static class QuizWord {
        String word;
        String hint;
        public QuizWord(String word, String hint) { this.word = word; this.hint = hint; }
    }

    // --- UI COMPONENTS ---
    private Spinner spinnerDifficulty;
    private TextView tvQuestionCount, tvScore, tvFeedback, tvAiStatus;
    private EditText etInput;
    private MaterialButton btnCheck;
    private FloatingActionButton fabSpeak, fabHint;

    // --- GAME DATA ---
    private ArrayList<QuizWord> easyList = new ArrayList<>();
    private ArrayList<QuizWord> mediumList = new ArrayList<>();
    private ArrayList<QuizWord> hardList = new ArrayList<>();

    private List<QuizWord> currentSessionList = new ArrayList<>();
    private QuizWord currentQuizWord;
    private String currentDifficulty = "Easy";

    private int score = 0;
    private int questionCount = 1;

    // --- HELPERS ---
    private TextToSpeech tts;
    private GeminiHelper geminiHelper;
    private Set<String> knownWordsSet = new HashSet<>();
    private CountDownTimer aiTimer;

    // Performance: Background Loader
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    // Runnable to move to next question automatically
    private Runnable autoAdvanceRunnable = () -> {
        if (!isFinishing() && !isDestroyed()) {
            questionCount++;
            tvQuestionCount.setText("Q: " + questionCount);
            loadNextWord();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 1. Init UI first (so user sees the screen immediately)
        initViews();

        // 2. Load Data in BACKGROUND (Performance Boost)
        geminiHelper = new GeminiHelper();
        loadDataInBackground();

        // 3. Init TTS
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.US);
            }
        });

        // 4. Setup Back Button Logic
        setupBackPressHandler();
    }

    // --- OPTIMIZATION: LOAD DATA OFF MAIN THREAD ---
    private void loadDataInBackground() {
        // Disable buttons while loading
        btnCheck.setEnabled(false);
        btnCheck.setText("LOADING...");

        executor.execute(() -> {
            // Heavy lifting happens here (File reading)
            loadAllWordsFromCSV();
            loadSavedWords();

            // Update UI on Main Thread when done
            runOnUiThread(() -> {
                if (isFinishing()) return; // Safety check
                btnCheck.setEnabled(true);
                btnCheck.setText("CHECK ANSWER");
                changeDifficulty("Easy");
            });
        });
    }

    private void loadAllWordsFromCSV() {
        easyList = loadCsvFile(R.raw.easy_questions);
        mediumList = loadCsvFile(R.raw.medium_questions);
        hardList = loadCsvFile(R.raw.hard_questions);

        addToKnownSet(easyList);
        addToKnownSet(mediumList);
        addToKnownSet(hardList);
    }

    private ArrayList<QuizWord> loadCsvFile(int resourceId) {
        ArrayList<QuizWord> tempList = new ArrayList<>();
        try {
            InputStream is = getResources().openRawResource(resourceId);
            BufferedReader reader = new BufferedReader(new InputStreamReader(is));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",", 2);
                if (parts.length >= 2) {
                    tempList.add(new QuizWord(parts[0].trim().toUpperCase(), parts[1].trim()));
                }
            }
            reader.close();
        } catch (Exception e) { e.printStackTrace(); }
        return tempList;
    }

    // --- LIFECYCLE HANDLING (AGGRESSIVE CLEANUP) ---

    @Override
    protected void onPause() {
        super.onPause();
        // 1. Stop Speaking immediately
        if (tts != null && tts.isSpeaking()) {
            tts.stop();
        }
        // 2. Kill AI Timer
        if (aiTimer != null) {
            aiTimer.cancel();
        }
        // 3. Kill Auto-Advance Timer
        if (etInput != null) {
            etInput.removeCallbacks(autoAdvanceRunnable);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Further cleanup if the app is no longer visible
        if (aiTimer != null) aiTimer.cancel();
    }

    @Override
    protected void onDestroy() {
        // Complete Shutdown
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (aiTimer != null) aiTimer.cancel();
        if (executor != null) executor.shutdown(); // Stop background threads
        super.onDestroy();
    }

    // --- UI SETUP & LOGIC ---

    private void setupBackPressHandler() {
        OnBackPressedCallback callback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                boolean hasTyped = !etInput.getText().toString().trim().isEmpty();
                if (questionCount == 1 && score == 0 && !hasTyped) {
                    finish();
                    return;
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Exit Spelling Bee?")
                        .setMessage("Your current session score will be lost.")
                        .setPositiveButton("Exit", (dialog, which) -> finish())
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, callback);
    }

    private void initViews() {
        tvQuestionCount = findViewById(R.id.tvQuestionCount);
        tvScore = findViewById(R.id.tvScore);
        tvFeedback = findViewById(R.id.tvFeedback);
        tvAiStatus = findViewById(R.id.tvAiStatus);
        etInput = findViewById(R.id.etSpellingInput);
        btnCheck = findViewById(R.id.btnCheck);
        fabSpeak = findViewById(R.id.fabSpeak);
        fabHint = findViewById(R.id.fabHint);
        spinnerDifficulty = findViewById(R.id.spinnerDifficulty);

        // Security: No Suggestions, No Clipboard
        etInput.setInputType(android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        etInput.setPrivateImeOptions("nm");
        etInput.setLongClickable(false);
        etInput.setTextIsSelectable(false);
        etInput.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) { return false; }
            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) { return false; }
            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) { return false; }
            @Override
            public void onDestroyActionMode(ActionMode mode) { }
        });

        // Spinner Setup
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this, R.array.difficulty_array, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDifficulty.setAdapter(adapter);

        spinnerDifficulty.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            boolean isInitialLoad = true;

            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String selected = parent.getItemAtPosition(position).toString();

                if (selected.equals(currentDifficulty)) return;
                if (isInitialLoad) { isInitialLoad = false; return; }

                boolean hasTyped = !etInput.getText().toString().trim().isEmpty();

                if (score > 0 || questionCount > 1 || hasTyped) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Switch Difficulty?")
                            .setMessage("Current progress will be lost. Switch to " + selected + "?")
                            .setPositiveButton("Yes", (dialog, which) -> changeDifficulty(selected))
                            .setNegativeButton("No", (dialog, which) -> {
                                int oldIndex = adapter.getPosition(currentDifficulty);
                                spinnerDifficulty.setSelection(oldIndex);
                            })
                            .setCancelable(false)
                            .show();
                } else {
                    changeDifficulty(selected);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        btnCheck.setOnClickListener(v -> checkAnswer());
        fabSpeak.setOnClickListener(v -> speakCurrentWord());
        fabHint.setOnClickListener(v -> showHint());
    }

    private void changeDifficulty(String diff) {
        currentDifficulty = diff;
        questionCount = 1;
        score = 0;
        tvScore.setText("Score: " + score);
        tvQuestionCount.setText("Q: " + questionCount);

        // Prepare list on main thread (it's fast since data is already loaded)
        currentSessionList.clear();
        currentSessionList.addAll(getCurrentMasterList());
        Collections.shuffle(currentSessionList);

        loadNextWord();
        startAiGeneration();
    }

    private void loadNextWord() {
        etInput.setText("");
        tvFeedback.setText("");
        tvFeedback.setTextColor(Color.parseColor("#555555"));

        if (currentSessionList.isEmpty()) {
            tvFeedback.setText("No more questions!");
            tvFeedback.setTextColor(Color.parseColor("#E91E63"));
            etInput.setEnabled(false);
            etInput.setHint("Done!");
            btnCheck.setEnabled(false);
            btnCheck.setText("FINISHED");
            return;
        }

        etInput.setEnabled(true);
        etInput.setHint("Type spelling here...");
        btnCheck.setEnabled(true);
        btnCheck.setText("CHECK ANSWER");
        fabSpeak.setEnabled(true);
        fabHint.setEnabled(true);

        currentQuizWord = currentSessionList.remove(0);
    }

    private void checkAnswer() {
        if (!btnCheck.isEnabled()) return;

        String input = etInput.getText().toString().trim();
        if (input.isEmpty()) {
            shakeInput();
            etInput.setError("Type something!");
            return;
        }

        etInput.setEnabled(false);
        btnCheck.setEnabled(false);

        if (input.equalsIgnoreCase(currentQuizWord.word)) {
            score++;
            tvScore.setText("Score: " + score);
            tvFeedback.setText("Correct! 🎉");
            tvFeedback.setTextColor(Color.parseColor("#4CAF50"));
        } else {
            shakeInput();
            tvFeedback.setText("Wrong! It was: " + currentQuizWord.word);
            tvFeedback.setTextColor(Color.RED);
        }

        etInput.postDelayed(autoAdvanceRunnable, 1500);
    }

    private void shakeInput() {
        etInput.animate()
                .translationX(25f)
                .setDuration(100)
                .setInterpolator(new CycleInterpolator(2))
                .withEndAction(() -> etInput.setTranslationX(0f))
                .start();
    }

    private void speakCurrentWord() {
        if (currentQuizWord != null && tts != null) {
            tts.speak(currentQuizWord.word, TextToSpeech.QUEUE_FLUSH, null, null);
        }
    }

    private void showHint() {
        if (currentQuizWord != null) {
            tvFeedback.setText("Hint: " + currentQuizWord.hint);
            tvFeedback.setTextColor(Color.parseColor("#FF9800"));
        }
    }

    private ArrayList<QuizWord> getCurrentMasterList() {
        if (currentDifficulty.equalsIgnoreCase("Easy")) return easyList;
        if (currentDifficulty.equalsIgnoreCase("Medium")) return mediumList;
        return hardList;
    }

    // --- AI LOGIC ---
    private void startAiGeneration() {
        if (aiTimer != null) aiTimer.cancel();

        // Only run AI if app is visible
        if (isFinishing() || isDestroyed()) return;

        fetchMoreWordsBackground();

        aiTimer = new CountDownTimer(6000, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (isFinishing()) { cancel(); return; }
                tvAiStatus.setText("AI Generating Question... " + (millisUntilFinished / 1000) + "s");
                tvAiStatus.setTextColor(Color.parseColor("#E91E63"));
            }
            @Override
            public void onFinish() {
                if (!isFinishing()) tvAiStatus.setText("AI Finishing up...");
            }
        }.start();
    }

    private void fetchMoreWordsBackground() {
        List<String> avoidList = new ArrayList<>();
        ArrayList<QuizWord> source = getCurrentMasterList();
        for(int i=0; i<Math.min(source.size(), 20); i++) avoidList.add(source.get(i).word);

        geminiHelper.fetchNewWords(currentDifficulty, avoidList, new GeminiHelper.GeminiCallback() {
            @Override
            public void onSuccess(List<QuizWord> newWords) {
                // Background processing
                int added = 0;
                for (QuizWord qw : newWords) {
                    if (!knownWordsSet.contains(qw.word)) {
                        getCurrentMasterList().add(qw);
                        knownWordsSet.add(qw.word);
                        saveNewWordToStorage(currentDifficulty, qw);
                        added++;
                    }
                }

                // Update UI safely
                final int finalAdded = added;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (aiTimer != null) aiTimer.cancel();

                    if (finalAdded > 0) {
                        tvAiStatus.setText("✅ AI Ready (" + finalAdded + " new questions added)");
                        tvAiStatus.setTextColor(Color.parseColor("#4CAF50"));
                    } else {
                        tvAiStatus.setText("AI: No new words found.");
                    }
                });
            }
            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (aiTimer != null) aiTimer.cancel();
                    tvAiStatus.setText("⚠️ AI Offline (Using Backup)");
                    tvAiStatus.setTextColor(Color.GRAY);
                });
            }
        });
    }

    // --- DATA HANDLING ---
    private void addToKnownSet(List<QuizWord> list) {
        for(QuizWord q : list) knownWordsSet.add(q.word);
    }

    private void saveNewWordToStorage(String difficulty, QuizWord word) {
        // Use Executor to save off main thread if needed, but SharedPreferences apply() is async already
        SharedPreferences prefs = getSharedPreferences("AI_Learned_Words", Context.MODE_PRIVATE);
        String existingJson = prefs.getString(difficulty, "[]");
        try {
            JSONArray jsonArray = new JSONArray(existingJson);
            JSONObject jsonObj = new JSONObject();
            jsonObj.put("w", word.word);
            jsonObj.put("h", word.hint);
            jsonArray.put(jsonObj);
            prefs.edit().putString(difficulty, jsonArray.toString()).apply();
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void loadSavedWords() {
        loadListFromStorage("Easy", easyList);
        loadListFromStorage("Medium", mediumList);
        loadListFromStorage("Hard", hardList);
    }

    private void loadListFromStorage(String key, ArrayList<QuizWord> targetList) {
        SharedPreferences prefs = getSharedPreferences("AI_Learned_Words", Context.MODE_PRIVATE);
        String jsonStr = prefs.getString(key, "[]");
        try {
            JSONArray jsonArray = new JSONArray(jsonStr);
            for (int i = 0; i < jsonArray.length(); i++) {
                JSONObject o = jsonArray.getJSONObject(i);
                String w = o.getString("w");
                String h = o.getString("h");
                if (!knownWordsSet.contains(w)) {
                    QuizWord qw = new QuizWord(w, h);
                    targetList.add(qw);
                    knownWordsSet.add(w);
                }
            }
        } catch (Exception e) { e.printStackTrace(); }
    }
}