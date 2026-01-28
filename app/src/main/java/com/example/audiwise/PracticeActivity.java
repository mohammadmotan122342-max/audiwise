package com.example.audiwise;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class PracticeActivity extends AppCompatActivity {

    // =============================================================================================
    // SECTION 1: DATA MODEL & CONSTANTS
    // =============================================================================================

    static class QuizWord {
        String word;
        String hint;
        public QuizWord(String word, String hint) { this.word = word; this.hint = hint; }
    }

    private final int COL_GREEN = Color.parseColor("#4CAF50");
    private final int COL_GRAY = Color.parseColor("#E0E0E0");
    private final int COL_SELECTED = Color.parseColor("#2196F3");
    private final int COL_LOCKED = Color.DKGRAY;
    private final int LEVEL_TARGET = 10;

    // =============================================================================================
    // SECTION 2: UI VARIABLES
    // =============================================================================================

    private LinearLayout gameArea, layoutHearts;
    private MaterialButton btnEasy, btnMedium, btnHard, btnCheck;
    private FloatingActionButton fabHint;
    private MaterialButton[] levelButtons = new MaterialButton[5];
    private ImageView[] heartViews = new ImageView[3];
    private TextView tvPuzzle, tvProgress, tvInstruction, tvHintText, tvTimer;
    private EditText etInput;
    private ProgressBar progressBar;

    // =============================================================================================
    // SECTION 3: GAME STATE
    // =============================================================================================

    private String currentDifficulty = "";
    private int currentLevel = 0;
    private String currentWord = "";
    private QuizWord currentQuizWord;

    private boolean isGameInProgress = false;
    private int correctAnswersCount = 0;
    private int lives = 3;

    // Timer Logic
    private CountDownTimer gameTimer;
    private long totalTimeLimit = 15000; // The starting time
    private long timeLeftInMillis = 15000; // Tracks current time left for Pausing

    private ToneGenerator toneGen;
    private Handler gameHandler = new Handler();
    private Handler instructionHandler = new Handler();

    private Runnable hideInstructionRunnable = () -> {
        tvInstruction.animate().alpha(0f).setDuration(600)
                .withEndAction(() -> tvInstruction.setVisibility(View.GONE)).start();
    };

    // =============================================================================================
    // SECTION 4: DATA LISTS
    // =============================================================================================

    private List<QuizWord> sessionWordList = new ArrayList<>();
    private static List<QuizWord> easyList1, mediumList1, hardList1;
    private static List<QuizWord> easyList2, mediumList2, hardList2;

    // =============================================================================================
    // SECTION 5: INITIALIZATION & SETUP
    // =============================================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_practice);

        try {
            toneGen = new ToneGenerator(AudioManager.STREAM_MUSIC, 100);
        } catch (Exception e) { e.printStackTrace(); }

        initLists();
        initViews();
        setupListeners();
        setupBackPressHandler();

        resetUIState();
        showInstruction("Step 1: Choose Difficulty", "#E91E63");
    }

    // =============================================================================================
    // SECTION 5.5: LIFECYCLE HANDLING (FIX FOR MINIMIZING APP)
    // =============================================================================================

    @Override
    protected void onPause() {
        super.onPause();
        // If the game is running, STOP the timer so it doesn't run in background
        if (isGameInProgress && gameTimer != null) {
            gameTimer.cancel();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // If we come back and the game was in progress, RESUME the timer
        if (isGameInProgress && timeLeftInMillis > 0) {
            resumeTimer(timeLeftInMillis);
        }
    }

    // --- HANDLE BACK BUTTON PRESS ---
    private void setupBackPressHandler() {
        OnBackPressedCallback callback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (gameArea.getVisibility() == View.VISIBLE) {
                    showExitConfirmationDialog();
                } else {
                    finish(); // Exit Activity
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, callback);
    }

    private void showExitConfirmationDialog() {
        if (gameTimer != null) gameTimer.cancel(); // Pause Timer

        new AlertDialog.Builder(this)
                .setTitle("Exit Game?")
                .setMessage("Your progress will be lost.")
                .setPositiveButton("Yes, Exit", (dialog, which) -> {
                    isGameInProgress = false;
                    resetUIState();
                    showInstruction("Step 1: Choose Difficulty", "#E91E63");
                })
                .setNegativeButton("No, Resume", (dialog, which) -> {
                    if (isGameInProgress) {
                        resumeTimer(timeLeftInMillis); // Resume Timer
                    }
                })
                .setCancelable(false)
                .show();
    }

    private void initViews() {
        gameArea = findViewById(R.id.gameArea);
        layoutHearts = findViewById(R.id.layoutHearts);
        tvInstruction = findViewById(R.id.tvInstruction);
        tvHintText = findViewById(R.id.tvHintText);
        tvTimer = findViewById(R.id.tvTimer);
        heartViews[0] = findViewById(R.id.heart1);
        heartViews[1] = findViewById(R.id.heart2);
        heartViews[2] = findViewById(R.id.heart3);
        btnEasy = findViewById(R.id.btnEasy);
        btnMedium = findViewById(R.id.btnMedium);
        btnHard = findViewById(R.id.btnHard);
        btnCheck = findViewById(R.id.btnCheck);
        fabHint = findViewById(R.id.fabHint);
        tvPuzzle = findViewById(R.id.tvPuzzle);
        etInput = findViewById(R.id.etSpellingInput);
        progressBar = findViewById(R.id.progressBar);
        tvProgress = findViewById(R.id.tvProgress);
        levelButtons[0] = findViewById(R.id.btnLevel1);
        levelButtons[1] = findViewById(R.id.btnLevel2);
        levelButtons[2] = findViewById(R.id.btnLevel3);
        levelButtons[3] = findViewById(R.id.btnLevel4);
        levelButtons[4] = findViewById(R.id.btnLevel5);

        // ---------------------------------------------------------
        // DISABLE KEYBOARD SUGGESTIONS & AUTO-CORRECT
        // ---------------------------------------------------------
        etInput.setInputType(android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        etInput.setPrivateImeOptions("nm");

        // ---------------------------------------------------------
        // DISABLE CLIPBOARD (Copy/Paste/Select All)
        // ---------------------------------------------------------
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
    }

    // =============================================================================================
    // SECTION 6: GAME LOGIC
    // =============================================================================================

    private void startLevel(int level) {
        currentLevel = level;

        if (gameTimer != null) gameTimer.cancel();
        gameHandler.removeCallbacksAndMessages(null);

        gameArea.setVisibility(View.VISIBLE);
        layoutHearts.setVisibility(View.VISIBLE);
        tvTimer.setVisibility(View.VISIBLE);

        // Set Time based on Difficulty
        int timeSeconds;
        if (currentDifficulty.equals("Easy")) timeSeconds = 15;
        else timeSeconds = 10;

        totalTimeLimit = (timeSeconds + 1) * 1000L;
        timeLeftInMillis = totalTimeLimit;

        showInstruction("GO! " + timeSeconds + "s per word!", "#4CAF50");
        instructionHandler.postDelayed(hideInstructionRunnable, 2500);

        prepareWordDeck();
        resetBoard();
        loadNewWord();
        updateLevelButtonsVisuals();
    }

    private void loadNewWord() {
        if (gameTimer != null) gameTimer.cancel();

        isGameInProgress = true;
        etInput.setEnabled(true);
        btnCheck.setEnabled(true);
        etInput.setText("");
        etInput.setError(null);
        tvHintText.setVisibility(View.GONE);
        tvPuzzle.setTextColor(Color.parseColor("#1565C0"));

        etInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(etInput, InputMethodManager.SHOW_IMPLICIT);

        if (sessionWordList.isEmpty()) prepareWordDeck();

        currentQuizWord = sessionWordList.remove(0);
        currentWord = currentQuizWord.word;

        String displayString = "";
        if (currentLevel == 1) {
            displayString = currentWord.replaceAll("[AEIOUaeiou]", "_ ");
            tvPuzzle.setTextColor(Color.parseColor("#1565C0"));
        } else if (currentLevel == 2) {
            displayString = scrambleWord(currentWord);
            tvPuzzle.setTextColor(Color.parseColor("#FF9800"));
        } else {
            displayString = currentWord.replaceAll(".", "_ ");
        }

        tvPuzzle.setText(displayString);
        resumeTimer(totalTimeLimit);
    }

    private void resumeTimer(long duration) {
        tvTimer.setTextColor(Color.parseColor("#E91E63"));

        if (gameTimer != null) gameTimer.cancel();

        gameTimer = new CountDownTimer(duration, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                timeLeftInMillis = millisUntilFinished;
                long secondsLeft = millisUntilFinished / 1000;
                tvTimer.setText(secondsLeft + "s");

                if (secondsLeft <= 3) {
                    tvTimer.setTextColor(Color.RED);
                    if (toneGen != null) toneGen.startTone(ToneGenerator.TONE_CDMA_PIP, 150);
                }
            }

            @Override
            public void onFinish() {
                tvTimer.setText("0s");
                timeLeftInMillis = 0;
                if (isGameInProgress) handleTimeUp();
            }
        }.start();
    }

    private void handleTimeUp() {
        // Prevent double-calling if app was minimized during finish
        if(!isGameInProgress) return;

        etInput.setEnabled(false);
        btnCheck.setEnabled(false);

        // Smart Check
        String userInput = etInput.getText().toString().trim();

        if (userInput.equalsIgnoreCase(currentWord)) {
            showInstruction("Saved by the bell!", "#4CAF50");
            processCorrectAnswer();
        } else {
            isGameInProgress = false;
            showInstruction("TIME'S UP!", "#D32F2F");
            etInput.setError("Time's Up!");
            processWrongAnswer();
        }
    }

    private void checkAnswer() {
        if (!isGameInProgress) return;

        String input = etInput.getText().toString().trim();
        if (input.isEmpty()) {
            shakeInput();
            etInput.setError("Type a word!");
            return;
        }

        if (input.equalsIgnoreCase(currentWord)) {
            processCorrectAnswer();
        } else {
            processWrongAnswer();
        }
    }

    private void processCorrectAnswer() {
        if(gameTimer != null) gameTimer.cancel();

        correctAnswersCount++;
        if (progressBar != null) progressBar.setProgress(correctAnswersCount);
        tvProgress.setText("Progress: " + correctAnswersCount + "/" + LEVEL_TARGET);

        tvPuzzle.setText(currentWord);
        tvPuzzle.setTextColor(COL_GREEN);
        vibratePhone(50);

        if (correctAnswersCount >= LEVEL_TARGET) {
            markLevelComplete();
        } else {
            gameHandler.postDelayed(this::loadNewWord, 1000);
        }
    }

    private void processWrongAnswer() {
        if(gameTimer != null) gameTimer.cancel();

        lives--;
        shakeInput();
        vibratePhone(300);

        if(lives >= 0 && lives < 3) {
            heartViews[lives].animate().scaleX(0f).scaleY(0f).alpha(0f).setDuration(500).start();
        }

        tvPuzzle.setText(currentWord);
        tvPuzzle.setTextColor(Color.RED);

        if (lives <= 0) {
            gameHandler.postDelayed(this::showGameOverDialog, 1500);
        } else {
            gameHandler.postDelayed(() -> {
                tvInstruction.setVisibility(View.GONE);
                loadNewWord();
            }, 2000);
        }
    }

    // =============================================================================================
    // SECTION 7: DATA LOADING & UTILS
    // =============================================================================================

    private List<QuizWord> loadFromCsv(int resourceId) {
        List<QuizWord> words = new ArrayList<>();
        try {
            InputStream inputStream = getResources().openRawResource(resourceId);
            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",", 2);
                if (parts.length >= 2) {
                    words.add(new QuizWord(parts[0].trim().toUpperCase(), parts[1].trim()));
                }
            }
            reader.close();
        } catch (Exception e) { e.printStackTrace(); }
        return words;
    }

    private void initLists() {
        if (easyList1 != null && !easyList1.isEmpty()) return;
        easyList1 = loadFromCsv(R.raw.easy_level1);
        mediumList1 = loadFromCsv(R.raw.medium_level1);
        hardList1 = loadFromCsv(R.raw.hard_level1);
        easyList2 = loadFromCsv(R.raw.easy_level2);
        mediumList2 = loadFromCsv(R.raw.medium_level2);
        hardList2 = loadFromCsv(R.raw.hard_level2);
    }

    private void prepareWordDeck() {
        sessionWordList.clear();
        List<QuizWord> sourceList = new ArrayList<>();
        if (currentDifficulty.equals("Easy")) sourceList = (currentLevel == 1) ? easyList1 : easyList2;
        else if (currentDifficulty.equals("Medium")) sourceList = (currentLevel == 1) ? mediumList1 : mediumList2;
        else sourceList = (currentLevel == 1) ? hardList1 : hardList2;
        sessionWordList.addAll(sourceList);
        Collections.shuffle(sessionWordList);
    }

    // =============================================================================================
    // SECTION 8: HELPERS
    // =============================================================================================

    private String scrambleWord(String word) {
        List<String> letters = Arrays.asList(word.split(""));
        Collections.shuffle(letters);
        StringBuilder scrambled = new StringBuilder();
        for (String letter : letters) scrambled.append(letter).append("  ");
        return scrambled.toString().trim();
    }

    private void shakeInput() {
        android.animation.ObjectAnimator shake = android.animation.ObjectAnimator.ofFloat(etInput, "translationX", 0, 25, -25, 25, -25, 15, -15, 6, -6, 0);
        shake.setDuration(500);
        shake.start();
    }

    private void vibratePhone(long millis) {
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null && v.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(millis);
            }
        }
    }

    private void confirmDifficultySwitch(String newDiff) {
        if (currentDifficulty.equals(newDiff)) return;
        if (gameArea.getVisibility() == View.VISIBLE) {
            showExitConfirmationDialog();
        } else {
            changeDifficulty(newDiff);
        }
    }

    private void changeDifficulty(String newDiff) {
        if (gameTimer != null) gameTimer.cancel();
        gameHandler.removeCallbacksAndMessages(null);
        isGameInProgress = false;
        currentDifficulty = newDiff;
        currentLevel = 0;
        resetUIState();
        updateLevelButtonsVisuals();
        showInstruction("Step 2: Choose Level", "#E91E63");
    }

    private void handleLevelClick(int level) {
        if (currentDifficulty.isEmpty()) {
            Toast.makeText(this, "Please choose a Difficulty first!", Toast.LENGTH_SHORT).show();
            return;
        }
        if (level > 2) {
            Toast.makeText(this, "Level " + level + " is coming soon!", Toast.LENGTH_SHORT).show();
            return;
        }
        SharedPreferences prefs = getSharedPreferences("GameProgress", Context.MODE_PRIVATE);
        boolean isComplete = prefs.getBoolean(currentDifficulty + "_" + level, false);
        if (isComplete) {
            new AlertDialog.Builder(this)
                    .setTitle("Level Completed! ✅")
                    .setMessage("Play again?")
                    .setPositiveButton("Yes", (d, w) -> startLevel(level))
                    .setNegativeButton("No", null).show();
        } else {
            startLevel(level);
        }
    }

    private void markLevelComplete() {
        isGameInProgress = false;
        if(gameTimer != null) gameTimer.cancel();
        getSharedPreferences("GameProgress", Context.MODE_PRIVATE)
                .edit().putBoolean(currentDifficulty + "_" + currentLevel, true).apply();
        updateLevelButtonsVisuals();
        new AlertDialog.Builder(this)
                .setTitle("🎉 Level Cleared!")
                .setMessage("Next level unlocked!")
                .setPositiveButton("Menu", (d, w) -> finish())
                .setNegativeButton("Stay Here", (d, w) -> {
                    currentLevel = 0;
                    resetUIState();
                    showInstruction("Step 2: Choose Level", "#E91E63");
                }).setCancelable(false).show();
    }

    private void showGameOverDialog() {
        new AlertDialog.Builder(this)
                .setTitle("💔 Out of Lives")
                .setMessage("Try again?")
                .setPositiveButton("Yes", (d, w) -> startLevel(currentLevel))
                .setNegativeButton("Exit", (d, w) -> finish())
                .setCancelable(false).show();
    }

    private void showHint() {
        if(currentQuizWord != null && isGameInProgress) {
            tvHintText.setText("Hint: " + currentQuizWord.hint);
            tvHintText.setVisibility(View.VISIBLE);
        }
    }

    private void resetBoard() {
        isGameInProgress = false;
        correctAnswersCount = 0;
        lives = 3;

        if (progressBar != null) {
            progressBar.setMax(LEVEL_TARGET);
            progressBar.setProgress(0);
        }
        tvProgress.setText("Progress: 0/" + LEVEL_TARGET);

        for (ImageView heart : heartViews) {
            heart.animate().cancel();
            heart.setAlpha(1f);
            heart.setScaleX(1f);
            heart.setScaleY(1f);
            heart.setVisibility(View.VISIBLE);
        }

        etInput.setText("");
        etInput.setEnabled(true);
        btnCheck.setEnabled(true);
        tvPuzzle.setTextColor(Color.parseColor("#1565C0"));
        tvHintText.setVisibility(View.GONE);

        if (gameTimer != null) gameTimer.cancel();
    }

    private void resetUIState() {
        gameArea.setVisibility(View.GONE);
        layoutHearts.setVisibility(View.GONE);
        tvTimer.setVisibility(View.GONE);
        updateLevelButtonsVisuals();
    }

    private void showInstruction(String text, String colorHex) {
        instructionHandler.removeCallbacks(hideInstructionRunnable);
        tvInstruction.animate().cancel();
        tvInstruction.setAlpha(1f);
        tvInstruction.setVisibility(View.VISIBLE);
        tvInstruction.setText(text);
        tvInstruction.setTextColor(Color.parseColor(colorHex));
    }

    private void updateLevelButtonsVisuals() {
        updateButtonColor(btnEasy, "Easy".equals(currentDifficulty));
        updateButtonColor(btnMedium, "Medium".equals(currentDifficulty));
        updateButtonColor(btnHard, "Hard".equals(currentDifficulty));
        SharedPreferences prefs = getSharedPreferences("GameProgress", Context.MODE_PRIVATE);
        for (int i = 0; i < 5; i++) {
            int levelNum = i + 1;
            MaterialButton btn = levelButtons[i];
            btn.setText(String.valueOf(levelNum));
            btn.setIcon(null);
            boolean isUnlocked = (levelNum == 1);
            if (levelNum > 1) {
                String prevKey = currentDifficulty + "_" + (levelNum - 1);
                isUnlocked = prefs.getBoolean(prevKey, false);
            }
            if (currentDifficulty.isEmpty()) {
                btn.setEnabled(false); btn.setAlpha(0.5f);
                btn.setBackgroundTintList(ColorStateList.valueOf(COL_GRAY));
                continue;
            }
            if (!isUnlocked) {
                btn.setEnabled(false); btn.setAlpha(0.4f);
                btn.setBackgroundTintList(ColorStateList.valueOf(COL_LOCKED));
                btn.setTextColor(Color.parseColor("#999999"));
            } else {
                btn.setEnabled(true); btn.setAlpha(1f);
                boolean isComplete = prefs.getBoolean(currentDifficulty + "_" + levelNum, false);
                if (isComplete) {
                    btn.setBackgroundTintList(ColorStateList.valueOf(COL_GREEN));
                    btn.setTextColor(Color.WHITE);
                } else if (currentLevel == levelNum) {
                    btn.setBackgroundTintList(ColorStateList.valueOf(COL_SELECTED));
                    btn.setTextColor(Color.WHITE);
                } else {
                    btn.setBackgroundTintList(ColorStateList.valueOf(COL_GRAY));
                    btn.setTextColor(Color.BLACK);
                }
            }
        }
    }

    private void updateButtonColor(MaterialButton btn, boolean isActive) {
        btn.setBackgroundTintList(ColorStateList.valueOf(isActive ? COL_SELECTED : COL_GRAY));
        btn.setTextColor(isActive ? Color.WHITE : Color.BLACK);
    }

    private void setupListeners() {
        btnEasy.setOnClickListener(v -> confirmDifficultySwitch("Easy"));
        btnMedium.setOnClickListener(v -> confirmDifficultySwitch("Medium"));
        btnHard.setOnClickListener(v -> confirmDifficultySwitch("Hard"));
        for (int i = 0; i < 5; i++) {
            final int lvl = i + 1;
            levelButtons[i].setOnClickListener(v -> handleLevelClick(lvl));
        }
        btnCheck.setOnClickListener(v -> checkAnswer());
        fabHint.setOnClickListener(v -> showHint());
    }

    @Override
    protected void onDestroy() {
        if (gameTimer != null) gameTimer.cancel();
        if (toneGen != null) toneGen.release();
        gameHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}