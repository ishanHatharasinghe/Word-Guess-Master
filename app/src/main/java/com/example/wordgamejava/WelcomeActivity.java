package com.example.wordgamejava;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;

public class WelcomeActivity extends AppCompatActivity {

    private static final String TAG = "WelcomeActivity";

    private MaterialButton btnStartGame;
    private MaterialButton btnViewLeaderboard;
    private TextView tvWelcomeMessage;
    private TextView tvHighScore;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);

        try {
            initializeViews();
            loadPreferences();
            setupClickListeners();
        } catch (Exception e) {
            Log.e(TAG, "Error initializing WelcomeActivity", e);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Update high score when returning from game
        loadPreferences();
    }

    private void initializeViews() {
        btnStartGame = findViewById(R.id.btnStartGame);
        btnViewLeaderboard = findViewById(R.id.btnViewLeaderboard);
        tvWelcomeMessage = findViewById(R.id.tvWelcomeMessage);
        tvHighScore = findViewById(R.id.tvHighScore);

        // Validate that views were found
        if (btnStartGame == null) {
            Log.e(TAG, "btnStartGame not found in layout");
        }
        if (btnViewLeaderboard == null) {
            Log.e(TAG, "btnViewLeaderboard not found in layout");
        }
        if (tvWelcomeMessage == null) {
            Log.e(TAG, "tvWelcomeMessage not found in layout");
        }
        if (tvHighScore == null) {
            Log.e(TAG, "tvHighScore not found in layout");
        }
    }

    private void loadPreferences() {
        try {
            prefs = getSharedPreferences("wordgame_prefs", MODE_PRIVATE);
            String playerName = prefs.getString("player_name", "");
            int highScore = prefs.getInt("high_score", 0);

            if (tvWelcomeMessage != null) {
                if (!playerName.isEmpty() && !playerName.equals("Anonymous Player")) {
                    tvWelcomeMessage.setText("Welcome back, " + playerName + "!");
                } else {
                    tvWelcomeMessage.setText("Welcome to Word Guess Master!");
                }
            }

            if (tvHighScore != null) {
                if (highScore > 0) {
                    tvHighScore.setVisibility(View.VISIBLE);
                    tvHighScore.setText("Your High Score: " + highScore);
                } else {
                    tvHighScore.setVisibility(View.GONE);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading preferences", e);
        }
    }

    private void setupClickListeners() {
        if (btnStartGame != null) {
            btnStartGame.setOnClickListener(v -> {
                try {
                    Intent intent = new Intent(WelcomeActivity.this, MainActivity.class);
                    startActivity(intent);
                } catch (Exception e) {
                    Log.e(TAG, "Error starting game", e);
                }
            });
        }

        if (btnViewLeaderboard != null) {
            btnViewLeaderboard.setOnClickListener(v -> {
                try {
                    Intent intent = new Intent(WelcomeActivity.this, LeaderboardActivity.class);
                    startActivity(intent);
                } catch (Exception e) {
                    Log.e(TAG, "Error opening leaderboard", e);
                }
            });
        }
    }
}