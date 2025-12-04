package com.example.wordgamejava;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "WordGameMain";

    //Constants & Configuration
    private static final int MAX_ATTEMPTS = 10;
    private static final int INITIAL_SCORE = 100;
    private static final int WRONG_GUESS_PENALTY = 10;
    private static final int HELP_PENALTY = 5;
    private static final int SKIP_PENALTY = 20;
    private static final int MIN_ATTEMPTS_FOR_HINT = 5;
    private static final String API_URL = "https://random-word-api.vercel.app/api?words=10";

    // UI Components
    private TextView tvMasked, tvScore, tvHighScore, tvAttempts, tvMessage, tvTimer, tvPlayerName;
    private EditText etGuess;
    private Button btnSubmit, btnLetter, btnLength, btnHint, btnNew, btnLeaderboard;
    private Button btnResetScore, btnShowWord, btnSkip, btnEditName, btnEndGame;
    private ProgressBar progressBar;

    // Game State
    private String secretWord;
    private String secretHint;
    private char[] maskedChars;
    private int score;
    private int attempts;
    private long startTimeMillis;
    private boolean timerRunning;
    private boolean gameCompleted;
    private int highScore;
    private String playerName;
    private SharedPreferences prefs;
    private Handler timerHandler;
    private Runnable timerRunnable;
    private boolean isFirstLaunch;

    // Firebase
    private DatabaseReference leaderboardRef;

    // API Words
    private List<String> apiWords;
    private int currentWordIndex;
    private ExecutorService executorService;

    // Fallback words in case API fails
    private final String[][] FALLBACK_WORDS = new String[][]{
            {"planet", "A celestial body orbiting a star"},
            {"garden", "Place where flowers and plants grow"},
            {"mobile", "Related to phone or something movable"},
            {"rhythm", "Pattern of beats in music"},
            {"puzzle", "A brain teaser or problem to solve"},
            {"coffee", "Popular morning energizer drink"},
            {"camera", "Device used for taking photographs"},
            {"library", "Place where you can borrow books"},
            {"fluffy", "Soft and light like cotton or clouds"},
            {"gravity", "Natural force that pulls objects down"},
            {"journal", "Personal diary or record book"},
            {"orchard", "Farm where fruit trees grow"},
            {"sunrise", "Beautiful early morning light"},
            {"blanket", "Covering that keeps you warm"},
            {"island", "Piece of land surrounded by water"},
            {"network", "System of interconnected elements"},
            {"diamond", "A precious and valuable gemstone"},
            {"stadium", "Large venue for sports and crowds"},
            {"museum", "Place that displays historical exhibits"},
            {"teacher", "Person who leads a classroom"},
            {"history", "Academic study of past events"},
            {"lantern", "Portable device that provides light"},
            {"voyage", "A long and adventurous journey"},
            {"painter", "Artist who creates works with paint"},
            {"harvest", "Process of collecting ripe crops"},
            {"mystery", "Something that is difficult to understand"},
            {"freedom", "The state of being free and independent"},
            {"thunder", "Loud sound that follows lightning"},
            {"rainbow", "Colorful arc that appears after rain"},
            {"volcano", "Mountain that can erupt with lava"}
    };

    //Initialization Methods
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        try {
            initializeViews();
            initializePreferences();
            initializeFirebase();
            initializeTimer();
            setupClickListeners();

            // Initialize executor service for API calls
            executorService = Executors.newSingleThreadExecutor();
            apiWords = new ArrayList<>();
            currentWordIndex = 0;

            // Check if this is first launch or name is not set
            if (isFirstLaunch || playerName.equals("Anonymous Player") || TextUtils.isEmpty(playerName)) {
                showNameInputDialog(true); // true = required
            } else {
                // Fetch words from API and start game
                fetchWordsFromAPI();
            }

            Log.d(TAG, "MainActivity initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Error initializing MainActivity", e);
            showErrorMessage("Failed to initialize game. Please restart the app.");
        }
    }

    private void initializeViews() {
        tvMasked = findViewById(R.id.tvMasked);
        tvScore = findViewById(R.id.tvScore);
        tvHighScore = findViewById(R.id.tvHighScore);
        tvAttempts = findViewById(R.id.tvAttempts);
        tvMessage = findViewById(R.id.tvMessage);
        tvTimer = findViewById(R.id.tvTimer);
        tvPlayerName = findViewById(R.id.tvPlayerName);
        etGuess = findViewById(R.id.etGuess);
        btnSubmit = findViewById(R.id.btnSubmit);
        btnLetter = findViewById(R.id.btnLetter);
        btnLength = findViewById(R.id.btnLength);
        btnHint = findViewById(R.id.btnHint);
        btnNew = findViewById(R.id.btnNew);
        btnLeaderboard = findViewById(R.id.btnLeaderboard);
        btnResetScore = findViewById(R.id.btnResetScore);
        btnShowWord = findViewById(R.id.btnShowWord);
        btnSkip = findViewById(R.id.btnSkip);
        btnEditName = findViewById(R.id.btnEditName);
        btnEndGame = findViewById(R.id.btnEndGame);
        progressBar = findViewById(R.id.progressBar);

        // Validate all views are found
        if (tvMasked == null || etGuess == null || btnSubmit == null) {
            throw new RuntimeException("Failed to initialize required UI components");
        }
    }

    private void initializePreferences() {
        try {
            prefs = getSharedPreferences("wordgame_prefs", MODE_PRIVATE);
            playerName = prefs.getString("player_name", "");
            highScore = prefs.getInt("high_score", 0);

            // Check if this is the first time the app is opened
            isFirstLaunch = prefs.getBoolean("first_launch", true);

            Log.d(TAG, "Preferences loaded: Player=" + playerName + ", HighScore=" + highScore + ", FirstLaunch=" + isFirstLaunch);
        } catch (Exception e) {
            Log.e(TAG, "Error loading preferences", e);
            // Set defaults
            playerName = "";
            highScore = 0;
            isFirstLaunch = true;
        }
    }

    private void showNameInputDialog(boolean isRequired) {
        try {
            final EditText nameInput = new EditText(this);
            nameInput.setHint("Enter your name");
            nameInput.setText(playerName.equals("Anonymous Player") ? "" : playerName);
            nameInput.setSelection(nameInput.getText().length());

            // Set input filters
            nameInput.setFilters(new InputFilter[]{
                    new InputFilter.LengthFilter(20), // Max 20 characters
                    (source, start, end, dest, dstart, dend) -> {
                        // Allow only letters, numbers, and spaces
                        for (int i = start; i < end; i++) {
                            char c = source.charAt(i);
                            if (!Character.isLetterOrDigit(c) && c != ' ') {
                                return "";
                            }
                        }
                        return null;
                    }
            });

            AlertDialog.Builder builder = new AlertDialog.Builder(this)
                    .setTitle(isFirstLaunch ? "Welcome to Word Guess Master!" : "Change Player Name")
                    .setMessage(isFirstLaunch ?
                            "Please enter your name to get started and track your scores:" :
                            "Enter your new player name:")
                    .setView(nameInput)
                    .setPositiveButton("Continue", (dialog, which) -> {
                        String name = nameInput.getText().toString().trim();
                        if (TextUtils.isEmpty(name)) {
                            name = "Anonymous Player";
                        }
                        savePlayerName(name);

                        if (isFirstLaunch) {
                            // Mark that first launch is complete
                            prefs.edit().putBoolean("first_launch", false).apply();
                            isFirstLaunch = false;
                            // Fetch words from API and start game
                            fetchWordsFromAPI();
                        } else {
                            updatePlayerNameDisplay();
                            showNotification("Name updated to: " + playerName, true);
                        }
                    });

            if (!isRequired) {
                builder.setNegativeButton("Cancel", null);
            }

            AlertDialog dialog = builder.create();

            // Make dialog non-cancelable if it's required (first launch)
            if (isRequired) {
                dialog.setCancelable(false);
                dialog.setCanceledOnTouchOutside(false);
            }

            dialog.show();

            // Focus on the input and show keyboard
            nameInput.requestFocus();

        } catch (Exception e) {
            Log.e(TAG, "Error showing name input dialog", e);
            if (isRequired) {
                // If we can't show the dialog and it's required, use a default name
                savePlayerName("Anonymous Player");
                if (isFirstLaunch) {
                    prefs.edit().putBoolean("first_launch", false).apply();
                    isFirstLaunch = false;
                    fetchWordsFromAPI();
                }
            }
        }
    }

    private void savePlayerName(String name) {
        try {
            playerName = name;
            if (prefs != null) {
                prefs.edit().putString("player_name", playerName).apply();
            }
            updatePlayerNameDisplay();
            Log.d(TAG, "Player name saved: " + playerName);
        } catch (Exception e) {
            Log.e(TAG, "Error saving player name", e);
        }
    }

    private void updatePlayerNameDisplay() {
        try {
            if (tvPlayerName != null) {
                tvPlayerName.setText("Player: " + playerName);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error updating player name display", e);
        }
    }

    private void initializeFirebase() {
        try {
            leaderboardRef = FirebaseDatabase.getInstance().getReference("leaderboard");
            Log.d(TAG, "Firebase initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Error initializing Firebase", e);
            showNotification("Leaderboard may not be available", false);
        }
    }

    private void initializeTimer() {
        timerHandler = new Handler(Looper.getMainLooper());
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (timerRunning && !gameCompleted) {
                    try {
                        long elapsed = (SystemClock.elapsedRealtime() - startTimeMillis) / 1000;
                        tvTimer.setText("Time: " + elapsed + "s");
                        timerHandler.postDelayed(this, 1000);
                    } catch (Exception e) {
                        Log.e(TAG, "Timer update error", e);
                        timerRunning = false;
                    }
                }
            }
        };
    }

    private void setupClickListeners() {
        btnSubmit.setOnClickListener(v -> submitGuess());
        btnLetter.setOnClickListener(v -> askForLetter());
        btnLength.setOnClickListener(v -> askForLength());
        btnHint.setOnClickListener(v -> showHint());
        btnNew.setOnClickListener(v -> startNewRound());
        btnLeaderboard.setOnClickListener(v -> openLeaderboard());
        btnResetScore.setOnClickListener(v -> resetScore());
        btnShowWord.setOnClickListener(v -> revealWord());
        btnSkip.setOnClickListener(v -> skipWord());
        btnEndGame.setOnClickListener(v -> endGame());

        // Add edit name button click listener
        if (btnEditName != null) {
            btnEditName.setOnClickListener(v -> showNameInputDialog(false)); // false = not required
        }

        // Enable submit on Enter key
        etGuess.setOnEditorActionListener((v, actionId, event) -> {
            submitGuess();
            return true;
        });
    }

    //API Integration
    private void fetchWordsFromAPI() {
        showLoading(true);
        disableGameControls();

        executorService.execute(() -> {
            try {
                URL url = new URL(API_URL);
                HttpURLConnection connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);

                int responseCode = connection.getResponseCode();

                if (responseCode == HttpURLConnection.HTTP_OK) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream()));
                    StringBuilder response = new StringBuilder();
                    String line;

                    while ((line = reader.readLine()) != null) {
                        response.append(line);
                    }
                    reader.close();

                    // Parse JSON response
                    JSONArray jsonArray = new JSONArray(response.toString());
                    List<String> words = new ArrayList<>();

                    for (int i = 0; i < jsonArray.length(); i++) {
                        String word = jsonArray.getString(i).toLowerCase().trim();
                        // Filter words (only accept words with 4-8 letters, alphabetic only)
                        if (word.length() >= 4 && word.length() <= 8 && word.matches("[a-z]+")) {
                            words.add(word);
                        }
                    }

                    // Update UI on main thread
                    runOnUiThread(() -> {
                        if (!words.isEmpty()) {
                            apiWords = words;
                            currentWordIndex = 0;
                            Log.d(TAG, "Fetched " + apiWords.size() + " words from API");
                            showNotification("Loaded " + apiWords.size() + " new words!", true);
                            startNewRound();
                        } else {
                            Log.w(TAG, "No valid words returned from API, using fallback");
                            useFallbackWords();
                        }
                        showLoading(false);
                        enableGameControls();
                    });

                } else {
                    Log.e(TAG, "API request failed with code: " + responseCode);
                    runOnUiThread(() -> {
                        useFallbackWords();
                        showLoading(false);
                        enableGameControls();
                    });
                }

                connection.disconnect();

            } catch (Exception e) {
                Log.e(TAG, "Error fetching words from API", e);
                runOnUiThread(() -> {
                    useFallbackWords();
                    showLoading(false);
                    enableGameControls();
                });
            }
        });
    }

    private void useFallbackWords() {
        apiWords = new ArrayList<>();
        Random random = new Random();

        // Randomly select 10 words from fallback
        List<String[]> tempList = new ArrayList<>(Arrays.asList(FALLBACK_WORDS));
        Collections.shuffle(tempList);

        for (int i = 0; i < Math.min(10, tempList.size()); i++) {
            apiWords.add(tempList.get(i)[0]);
        }

        currentWordIndex = 0;
        Log.d(TAG, "Using fallback words");
        showNotification("Using offline words (no internet connection)", false);
        startNewRound();
    }

    private void showLoading(boolean show) {
        try {
            if (progressBar != null) {
                progressBar.setVisibility(show ? View.VISIBLE : View.GONE);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error toggling loading state", e);
        }
    }

    private void disableGameControls() {
        try {
            btnSubmit.setEnabled(false);
            btnLetter.setEnabled(false);
            btnLength.setEnabled(false);
            btnHint.setEnabled(false);
            btnNew.setEnabled(false);
            btnSkip.setEnabled(false);
            btnShowWord.setEnabled(false);
            etGuess.setEnabled(false);
        } catch (Exception e) {
            Log.e(TAG, "Error disabling controls", e);
        }
    }

    private void enableGameControls() {
        try {
            etGuess.setEnabled(true);
            updateButtonStates();
        } catch (Exception e) {
            Log.e(TAG, "Error enabling controls", e);
        }
    }

    private void startNewRound() {
        try {
            // Check if we need to fetch new words
            if (apiWords.isEmpty() || currentWordIndex >= apiWords.size()) {
                fetchWordsFromAPI();
                return;
            }

            // Get the next word from the API list
            secretWord = apiWords.get(currentWordIndex);
            currentWordIndex++;

            // Generate a hint based on word characteristics
            secretHint = generateHintForWord(secretWord);

            maskedChars = new char[secretWord.length()];
            Arrays.fill(maskedChars, '_');

            score = INITIAL_SCORE;
            attempts = 0;
            gameCompleted = false;
            stopTimer();

            updateUI("New word selected! Start guessing to begin the timer.");
            updatePlayerNameDisplay();
            updateHintButtonState();

            // Clear input
            if (etGuess != null) {
                etGuess.setText("");
            }

            Log.d(TAG, "New round started with word: " + secretWord);
            showNotification("New word ready! Good luck, " + playerName + "!", true);

        } catch (Exception e) {
            Log.e(TAG, "Error starting new round", e);
            showErrorMessage("Failed to start new round. Please try again.");
        }
    }

    private String generateHintForWord(String word) {
        // Generate hints based on word characteristics
        int length = word.length();
        String firstLetter = String.valueOf(word.charAt(0)).toUpperCase();
        String lastLetter = String.valueOf(word.charAt(word.length() - 1)).toUpperCase();

        // Count vowels
        int vowels = 0;
        for (char c : word.toCharArray()) {
            if ("aeiou".indexOf(c) >= 0) vowels++;
        }

        return String.format("A %d-letter word starting with '%s' and ending with '%s'. Contains %d vowel(s).",
                length, firstLetter, lastLetter, vowels);
    }

    private void updateUI(String message) {
        try {
            // Update masked word display with proper spacing
            String displayWord = String.valueOf(maskedChars).replaceAll("", " ").trim();
            tvMasked.setText(displayWord);

            // Update score with color coding
            tvScore.setText("Score: " + score);
            if (score >= 80) {
                tvScore.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            } else if (score >= 50) {
                tvScore.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
            } else {
                tvScore.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
            }

            // Update other displays
            tvAttempts.setText("Attempts: " + attempts + "/" + MAX_ATTEMPTS);
            tvHighScore.setText("High Score: " + highScore);
            tvMessage.setText(message);

            // Update timer display
            if (!timerRunning) {
                tvTimer.setText("Time: 0s");
            }

            // Update player name display
            updatePlayerNameDisplay();

            // Update button states
            updateButtonStates();

        } catch (Exception e) {
            Log.e(TAG, "Error updating UI", e);
        }
    }

    private void updateButtonStates() {
        try {
            // Disable help buttons if not enough score
            boolean canAffordHelp = score >= HELP_PENALTY;
            btnLetter.setEnabled(canAffordHelp && !gameCompleted);
            btnLength.setEnabled(canAffordHelp && !gameCompleted);

            // Update hint button state
            updateHintButtonState();

            // Game control buttons
            btnSubmit.setEnabled(!gameCompleted);
            btnNew.setEnabled(true);
            btnSkip.setEnabled(!gameCompleted);
            btnShowWord.setEnabled(!gameCompleted);
            btnEndGame.setEnabled(true);

            // Name edit button is always enabled
            if (btnEditName != null) {
                btnEditName.setEnabled(true);
            }

        } catch (Exception e) {
            Log.e(TAG, "Error updating button states", e);
        }
    }

    private void updateHintButtonState() {
        try {
            boolean canShowHint = attempts >= MIN_ATTEMPTS_FOR_HINT &&
                    score >= HELP_PENALTY &&
                    !gameCompleted;
            btnHint.setEnabled(canShowHint);

            if (attempts < MIN_ATTEMPTS_FOR_HINT) {
                btnHint.setText("Hint\n(need " + (MIN_ATTEMPTS_FOR_HINT - attempts) + " more tries)");
            } else {
                btnHint.setText("Show Hint\n(-5 pts)");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error updating hint button", e);
        }
    }

    //Game Logic
    private void submitGuess() {
        try {
            String guess = etGuess.getText().toString().trim().toLowerCase();

            // Input validation
            if (TextUtils.isEmpty(guess)) {
                showNotification("Please enter a word!", false);
                return;
            }

            if (gameCompleted) {
                showNotification("Game already completed! Start a new round.", false);
                return;
            }

            // Start timer on first guess
            startTimerIfNeeded();

            if (guess.equals(secretWord)) {
                handleCorrectGuess();
            } else {
                handleIncorrectGuess();
            }

            // Clear input
            etGuess.setText("");

        } catch (Exception e) {
            Log.e(TAG, "Error submitting guess", e);
            showErrorMessage("Error processing your guess. Please try again.");
        }
    }


    //handleCorrectGuess()
    private void handleCorrectGuess() {
        try {
            int elapsedSeconds = getElapsedSeconds();
            gameCompleted = true;
            stopTimer();

            // Animate word reveal
            animateWordReveal();

            // Update high score
            updateHighScore();

            // Save to leaderboard
            saveToLeaderboard(score, elapsedSeconds);

            String message = String.format("Correct! You earned %d points in %d seconds!", score, elapsedSeconds);
            updateUI(message);
            showNotification("Congratulations, " + playerName + "! Word guessed correctly!", true);

            Log.d(TAG, "Word guessed correctly: " + secretWord + ", Score: " + score);

        } catch (Exception e) {
            Log.e(TAG, "Error handling correct guess", e);
            showErrorMessage("Error completing the game.");
        }
    }

    //handleIncorrectGuess()
    private void handleIncorrectGuess() {
        try {
            attempts++;
            score = Math.max(0, score - WRONG_GUESS_PENALTY);

            if (attempts >= MAX_ATTEMPTS) {
                // Game over - too many attempts
                gameCompleted = true;
                stopTimer();
                String message = "Game Over! The word was: " + secretWord.toUpperCase();
                updateUI(message);
                showNotification("Out of attempts! Better luck next time, " + playerName + ".", false);

                // Auto-start new round after delay
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    if (!isFinishing()) {
                        startNewRound();
                    }
                }, 3000);

            } else if (score <= 0) {
                // Game over - no score left
                gameCompleted = true;
                stopTimer();
                String message = "No points left! The word was: " + secretWord.toUpperCase();
                updateUI(message);
                showNotification("Score depleted! Starting fresh.", false);

                // Auto-start new round after delay
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    if (!isFinishing()) {
                        startNewRound();
                    }
                }, 3000);

            } else {
                // Continue playing
                int remainingAttempts = MAX_ATTEMPTS - attempts;
                String message = "Wrong guess! " + remainingAttempts + " attempts left.";
                updateUI(message);

                // Shake animation for wrong guess
                shakeView(etGuess);
            }

        } catch (Exception e) {
            Log.e(TAG, "Error handling incorrect guess", e);
        }
    }

    private void askForLetter() {
        if (!validateHelpAction(HELP_PENALTY)) return;

        try {
            final EditText input = new EditText(this);
            input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1)});
            input.setHint("Enter a single letter");

            new AlertDialog.Builder(this)
                    .setTitle("Ask for Letter (-" + HELP_PENALTY + " points)")
                    .setMessage("Enter a letter to check if it's in the word:")
                    .setView(input)
                    .setPositiveButton("Check", (dialog, which) -> {
                        String letterStr = input.getText().toString().toLowerCase().trim();

                        if (letterStr.length() != 1 || !letterStr.matches("[a-z]")) {
                            showNotification("Please enter a single letter!", false);
                            return;
                        }

                        processLetterGuess(letterStr.charAt(0));
                    })
                    .setNegativeButton("Cancel", null)
                    .show();

        } catch (Exception e) {
            Log.e(TAG, "Error in askForLetter", e);
            showErrorMessage("Error processing letter request.");
        }
    }

    private void processLetterGuess(char letter) {
        try {
            startTimerIfNeeded();
            score -= HELP_PENALTY;

            int letterCount = 0;
            for (int i = 0; i < secretWord.length(); i++) {
                if (secretWord.charAt(i) == letter) {
                    maskedChars[i] = letter;
                    letterCount++;
                }
            }

            if (letterCount > 0) {
                String message = String.format("Found %d '%s'%s!",
                        letterCount, letter, letterCount > 1 ? "s" : "");
                showNotification(message, true);

                // Check if word is complete
                if (String.valueOf(maskedChars).equals(secretWord)) {
                    handleCorrectGuess();
                    return;
                }
            } else {
                attempts++;
                String message = String.format("No '%s' found. Lost %d points.",
                        letter, HELP_PENALTY);
                showNotification(message, false);
            }

            updateUI("Letter checked: " + letter);

        } catch (Exception e) {
            Log.e(TAG, "Error processing letter guess", e);
            showErrorMessage("Error checking letter.");
        }
    }

    private void askForLength() {
        if (!validateHelpAction(HELP_PENALTY)) return;

        try {
            startTimerIfNeeded();
            score -= HELP_PENALTY;

            String message = "Word length: " + secretWord.length() + " letters";
            updateUI(message);
            showNotification("Length revealed: " + secretWord.length() + " letters", true);

        } catch (Exception e) {
            Log.e(TAG, "Error in askForLength", e);
            showErrorMessage("Error getting word length.");
        }
    }

    private void showHint() {
        if (attempts < MIN_ATTEMPTS_FOR_HINT) {
            showNotification("Need at least " + MIN_ATTEMPTS_FOR_HINT + " attempts before hint!", false);
            return;
        }

        if (!validateHelpAction(HELP_PENALTY)) return;

        try {
            startTimerIfNeeded();
            score -= HELP_PENALTY;

            String message = "Hint: " + secretHint;
            updateUI(message);
            showNotification("Hint revealed!", true);

        } catch (Exception e) {
            Log.e(TAG, "Error showing hint", e);
            showErrorMessage("Error showing hint.");
        }
    }

    private void skipWord() {
        try {
            new AlertDialog.Builder(this)
                    .setTitle("Skip Word")
                    .setMessage("Skip this word and lose " + SKIP_PENALTY + " points?")
                    .setPositiveButton("Skip", (dialog, which) -> {
                        score = Math.max(0, score - SKIP_PENALTY);
                        showNotification("Word skipped! -" + SKIP_PENALTY + " points", false);
                        startNewRound();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();

        } catch (Exception e) {
            Log.e(TAG, "Error skipping word", e);
            showErrorMessage("Error skipping word.");
        }
    }

    private void revealWord() {
        try {
            new AlertDialog.Builder(this)
                    .setTitle("Reveal Word")
                    .setMessage("This will reveal the word and reset your score to 0. Continue?")
                    .setPositiveButton("Reveal", (dialog, which) -> {
                        gameCompleted = true;
                        stopTimer();
                        tvMasked.setText(secretWord.toUpperCase());
                        score = 0;
                        updateUI("Word revealed: " + secretWord.toUpperCase() + ". Score reset to 0.");
                        showNotification("Word revealed! No points awarded.", false);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();

        } catch (Exception e) {
            Log.e(TAG, "Error revealing word", e);
            showErrorMessage("Error revealing word.");
        }
    }

    private void resetScore() {
        try {
            new AlertDialog.Builder(this)
                    .setTitle("Reset Score")
                    .setMessage("Reset your current score to " + INITIAL_SCORE + "?")
                    .setPositiveButton("Reset", (dialog, which) -> {
                        score = INITIAL_SCORE;
                        updateUI("Score reset to " + INITIAL_SCORE + "!");
                        showNotification("Score reset successfully!", true);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();

        } catch (Exception e) {
            Log.e(TAG, "Error resetting score", e);
            showErrorMessage("Error resetting score.");
        }
    }

    private void openLeaderboard() {
        try {
            Intent intent = new Intent(this, LeaderboardActivity.class);
            startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Error opening leaderboard", e);
            showErrorMessage("Error opening leaderboard.");
        }
    }

    // New method to handle ending the game
    private void endGame() {
        try {
            // If game is in progress and score is greater than 0, save to leaderboard
            if (!gameCompleted && score > 0 && timerRunning) {
                new AlertDialog.Builder(this)
                        .setTitle("End Game")
                        .setMessage("Do you want to save your current score of " + score + " points before ending?")
                        .setPositiveButton("Save & End", (dialog, which) -> {
                            // Save current score to leaderboard
                            int elapsedSeconds = getElapsedSeconds();
                            saveToLeaderboard(score, elapsedSeconds);

                            // Update high score if needed
                            updateHighScore();

                            // Return to welcome screen
                            finish();
                        })
                        .setNegativeButton("End Without Saving", (dialog, which) -> {
                            finish();
                        })
                        .setNeutralButton("Cancel", null)
                        .show();
            } else {
                // No active game or score is 0, just return to welcome
                finish();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error ending game", e);
            finish();
        }
    }

    private boolean validateHelpAction(int requiredPoints) {
        if (gameCompleted) {
            showNotification("Game already completed! Start a new round.", false);
            return false;
        }

        if (score < requiredPoints) {
            showNotification("Not enough points! Need " + requiredPoints + " points.", false);
            return false;
        }

        return true;
    }

    private void startTimerIfNeeded() {
        if (!timerRunning && !gameCompleted) {
            timerRunning = true;
            startTimeMillis = SystemClock.elapsedRealtime();
            timerHandler.post(timerRunnable);
            Log.d(TAG, "Timer started");
        }
    }

    private void stopTimer() {
        timerRunning = false;
        if (timerHandler != null && timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }
        Log.d(TAG, "Timer stopped");
    }

    private int getElapsedSeconds() {
        if (startTimeMillis > 0) {
            return (int) ((SystemClock.elapsedRealtime() - startTimeMillis) / 1000);
        }
        return 0;
    }

    private void updateHighScore() {
        try {
            if (score > highScore) {
                int oldHighScore = highScore;
                highScore = score;

                // Save to preferences
                if (prefs != null) {
                    prefs.edit().putInt("high_score", highScore).apply();
                }

                tvHighScore.setText("High Score: " + highScore);

                // Celebrate new high score
                if (oldHighScore > 0) {
                    showNotification("NEW HIGH SCORE: " + highScore + "!", true);
                    animateHighScore();
                }

                Log.d(TAG, "New high score: " + highScore);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error updating high score", e);
        }
    }

    //Leaderboard
    private void saveToLeaderboard(int finalScore, int timeSeconds) {
        try {
            if (leaderboardRef == null) {
                Log.w(TAG, "Leaderboard reference is null, skipping save");
                return;
            }

            String id = leaderboardRef.push().getKey();
            if (id == null) {
                Log.e(TAG, "Failed to generate leaderboard key");
                return;
            }

            Map<String, Object> entry = new HashMap<>();
            entry.put("name", playerName);
            entry.put("score", finalScore);
            entry.put("timeSeconds", timeSeconds);
            entry.put("date", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()));
            entry.put("word", secretWord);
            entry.put("attempts", attempts);

            leaderboardRef.child(id).setValue(entry)
                    .addOnSuccessListener(aVoid -> {
                        Log.d(TAG, "Leaderboard entry saved successfully");
                        showNotification("Score saved to leaderboard!", true);
                    })
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "Failed to save leaderboard entry", e);
                        showNotification("Failed to save to leaderboard", false);
                    });

        } catch (Exception e) {
            Log.e(TAG, "Error saving to leaderboard", e);
        }
    }

    private void showNotification(String message, boolean isSuccess) {
        try {
            if (findViewById(android.R.id.content) != null) {
                Snackbar snackbar = Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG);

                // Customize appearance based on success/failure
                View snackbarView = snackbar.getView();
                if (isSuccess) {
                    snackbarView.setBackgroundColor(getResources().getColor(android.R.color.holo_green_dark));
                } else {
                    snackbarView.setBackgroundColor(getResources().getColor(android.R.color.holo_red_dark));
                }

                snackbar.show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error showing notification", e);
            // Fallback to toast
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        }
    }

    private void showErrorMessage(String message) {
        try {
            new AlertDialog.Builder(this)
                    .setTitle("Error")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .setIcon(android.R.drawable.ic_dialog_alert)
                    .show();
        } catch (Exception e) {
            Log.e(TAG, "Error showing error dialog", e);
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }
    }

    // Animation methods
    private void animateWordReveal() {
        try {
            tvMasked.setText(secretWord.toUpperCase());

            ObjectAnimator scaleX = ObjectAnimator.ofFloat(tvMasked, "scaleX", 0.8f, 1.2f, 1.0f);
            ObjectAnimator scaleY = ObjectAnimator.ofFloat(tvMasked, "scaleY", 0.8f, 1.2f, 1.0f);

            scaleX.setDuration(600);
            scaleY.setDuration(600);
            scaleX.setInterpolator(new DecelerateInterpolator());
            scaleY.setInterpolator(new DecelerateInterpolator());

            scaleX.start();
            scaleY.start();

        } catch (Exception e) {
            Log.e(TAG, "Error animating word reveal", e);
        }
    }

    private void animateHighScore() {
        try {
            ValueAnimator colorAnimation = ValueAnimator.ofArgb(
                    getResources().getColor(android.R.color.black),
                    getResources().getColor(android.R.color.holo_orange_dark),
                    getResources().getColor(android.R.color.black)
            );
            colorAnimation.setDuration(1000);
            colorAnimation.addUpdateListener(animator ->
                    tvHighScore.setTextColor((Integer) animator.getAnimatedValue()));
            colorAnimation.start();

        } catch (Exception e) {
            Log.e(TAG, "Error animating high score", e);
        }
    }

    private void shakeView(View view) {
        try {
            ObjectAnimator shake = ObjectAnimator.ofFloat(view, "translationX", 0, 25, -25, 25, -25, 15, -15, 6, -6, 0);
            shake.setDuration(500);
            shake.start();
        } catch (Exception e) {
            Log.e(TAG, "Error shaking view", e);
        }
    }

    // Override onBackPressed to handle back button
    @Override
    public void onBackPressed() {
        endGame();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopTimer();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (timerRunning && !gameCompleted) {
            timerHandler.post(timerRunnable);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopTimer();
        if (timerHandler != null) {
            timerHandler.removeCallbacksAndMessages(null);
        }
        if (executorService != null && !executorService.isShutdown()) {
            executorService.shutdown();
        }
    }
}