package com.example.audiwise;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

public class StartPageActivity extends AppCompatActivity {

    // --- UI Components ---
    private LinearLayout layoutStart, layoutMenu;
    private MaterialButton btnStartGame, btnQuit;
    private MaterialButton btnRandom, btnPractice, btnQuiz;
    private ImageView imgAppLogo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_start_page);

        initViews();
        setupListeners();
        setupBackHandler(); // Handle back button navigation
    }

    private void initViews() {
        // Layout Containers
        layoutStart = findViewById(R.id.layoutStart);
        layoutMenu = findViewById(R.id.layoutMenu);

        // Main Screen Buttons
        btnStartGame = findViewById(R.id.btnStartGame);
        btnQuit = findViewById(R.id.btnQuit);

        // Menu Screen Buttons
        btnRandom = findViewById(R.id.btnRandom);
        btnPractice = findViewById(R.id.btnPractice);
        btnQuiz = findViewById(R.id.btnQuiz);

        // Logo (Optional: You can animate this if you want)
        imgAppLogo = findViewById(R.id.imgAppLogo);
    }

    private void setupListeners() {
        // --- MAIN SCREEN ACTIONS ---

        // 1. "Start Game" -> Hides Start Layout, Shows Menu Layout
        btnStartGame.setOnClickListener(v -> showMenu(true));

        // 2. "Quit" -> Closes the Application
        btnQuit.setOnClickListener(v -> {
            finishAffinity(); // Closes everything
            System.exit(0);
        });

        // --- MENU SCREEN ACTIONS ---

        // 3. "Random Question Test" -> Goes to MainActivity (The main game)
        btnRandom.setOnClickListener(v -> {
            Intent intent = new Intent(StartPageActivity.this, MainActivity.class);
            startActivity(intent);
        });

        // 4. "Practice Mode" -> Goes to PracticeActivity
        btnPractice.setOnClickListener(v -> {
            Intent intent = new Intent(StartPageActivity.this, PracticeActivity.class);
            startActivity(intent);
        });

        // 5. "Quiz Test" -> Placeholder (or new Activity if you have one)
        btnQuiz.setOnClickListener(v -> {
            // If you haven't made QuizActivity yet, show a Toast
            Toast.makeText(this, "Quiz Mode Coming Soon!", Toast.LENGTH_SHORT).show();

            // If/When you create QuizActivity, uncomment this:
            // Intent intent = new Intent(StartPageActivity.this, QuizActivity.class);
            // startActivity(intent);
        });
    }

    // Helper to toggle between Start Screen and Menu
    private void showMenu(boolean showMenu) {
        if (showMenu) {
            layoutStart.setVisibility(View.GONE);
            layoutMenu.setVisibility(View.VISIBLE);
        } else {
            layoutMenu.setVisibility(View.GONE);
            layoutStart.setVisibility(View.VISIBLE);
        }
    }

    // Handle Back Button: Go back to Start Screen if in Menu
    private void setupBackHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (layoutMenu.getVisibility() == View.VISIBLE) {
                    // If viewing the menu, go back to the start buttons
                    showMenu(false);
                } else {
                    // If at the start screen, close the app
                    finish();
                }
            }
        });
    }
}