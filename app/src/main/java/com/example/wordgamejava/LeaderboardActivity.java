package com.example.wordgamejava;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.database.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class LeaderboardActivity extends AppCompatActivity {

    private static final String TAG = "LeaderboardActivity";

    private ListView lvLeaderboard;
    private TextView tvEmptyState;
    private ProgressBar progressBar;
    private MaterialButton btnBack;
    private DatabaseReference leaderboardRef;
    private LeaderboardAdapter adapter;
    private final List<LeaderboardEntry> leaderboardList = new ArrayList<>();

    //Initialization
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_leaderboard);

        try {
            initializeViews();
            setupClickListeners();
            loadLeaderboard();
        } catch (Exception e) {
            Log.e(TAG, "Error initializing LeaderboardActivity", e);
        }
    }

    private void initializeViews() {
        lvLeaderboard = findViewById(R.id.lvLeaderboard);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        progressBar = findViewById(R.id.progressBar);
        btnBack = findViewById(R.id.btnBack);

        adapter = new LeaderboardAdapter();
        lvLeaderboard.setAdapter(adapter);
    }

    private void setupClickListeners() {
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
    }

    //Loading Data
    private void loadLeaderboard() {
        try {
            leaderboardRef = FirebaseDatabase.getInstance().getReference("leaderboard");
            leaderboardRef.addValueEventListener(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    try {
                        List<LeaderboardEntry> entries = new ArrayList<>();
                        for (DataSnapshot child : snapshot.getChildren()) {
                            Map<String, Object> map = (Map<String, Object>) child.getValue();
                            if (map != null) {
                                LeaderboardEntry entry = parseEntry(map);
                                if (entry != null) {
                                    entries.add(entry);
                                }
                            }
                        }

                        // Sort by score desc, then time asc
                        entries.sort((a, b) -> {
                            int scoreComparison = Integer.compare(b.score, a.score);
                            if (scoreComparison != 0) return scoreComparison;
                            return Integer.compare(a.timeSeconds, b.timeSeconds);
                        });

                        // Update UI on main thread
                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            leaderboardList.clear();
                            leaderboardList.addAll(entries.subList(0, Math.min(entries.size(), 50))); // Top 50

                            if (leaderboardList.isEmpty()) {
                                tvEmptyState.setVisibility(View.VISIBLE);
                                lvLeaderboard.setVisibility(View.GONE);
                            } else {
                                tvEmptyState.setVisibility(View.GONE);
                                lvLeaderboard.setVisibility(View.VISIBLE);
                                adapter.notifyDataSetChanged();
                            }
                        });

                    } catch (Exception e) {
                        Log.e(TAG, "Error processing leaderboard data", e);
                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            tvEmptyState.setText("Error loading leaderboard.\nPlease check your connection and try again.");
                            tvEmptyState.setVisibility(View.VISIBLE);
                        });
                    }
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Log.e(TAG, "Firebase error: " + error.getMessage());
                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        tvEmptyState.setText("Failed to load leaderboard.\nPlease try again later.");
                        tvEmptyState.setVisibility(View.VISIBLE);
                    });
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error setting up Firebase listener", e);
            progressBar.setVisibility(View.GONE);
            tvEmptyState.setText("Error connecting to leaderboard.\nPlease try again later.");
            tvEmptyState.setVisibility(View.VISIBLE);
        }
    }

    private LeaderboardEntry parseEntry(Map<String, Object> map) {
        try {
            LeaderboardEntry entry = new LeaderboardEntry();
            entry.name = (String) map.get("name");
            if (entry.name == null) entry.name = "Unknown Player";

            // Handle score (could be Integer or Long)
            Object scoreObj = map.get("score");
            if (scoreObj instanceof Integer) {
                entry.score = (Integer) scoreObj;
            } else if (scoreObj instanceof Long) {
                entry.score = ((Long) scoreObj).intValue();
            } else {
                entry.score = 0;
            }

            // Handle timeSeconds (could be Integer or Long)
            Object timeObj = map.get("timeSeconds");
            if (timeObj instanceof Integer) {
                entry.timeSeconds = (Integer) timeObj;
            } else if (timeObj instanceof Long) {
                entry.timeSeconds = ((Long) timeObj).intValue();
            } else {
                entry.timeSeconds = 0;
            }

            entry.date = (String) map.get("date");
            if (entry.date == null) entry.date = "Unknown Date";

            entry.word = (String) map.get("word");
            if (entry.word == null) entry.word = "";

            Object attemptsObj = map.get("attempts");
            if (attemptsObj instanceof Integer) {
                entry.attempts = (Integer) attemptsObj;
            } else if (attemptsObj instanceof Long) {
                entry.attempts = ((Long) attemptsObj).intValue();
            } else {
                entry.attempts = 0;
            }

            return entry;
        } catch (Exception e) {
            Log.e(TAG, "Error parsing entry", e);
            return null;
        }
    }

    private class LeaderboardAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return leaderboardList.size();
        }

        @Override
        public LeaderboardEntry getItem(int position) {
            return leaderboardList.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView;
            ViewHolder holder;

            if (view == null) {
                view = LayoutInflater.from(LeaderboardActivity.this)
                        .inflate(R.layout.leaderboard_item, parent, false);
                holder = new ViewHolder();
                holder.tvRank = view.findViewById(R.id.tvRank);
                holder.tvName = view.findViewById(R.id.tvName);
                holder.tvScore = view.findViewById(R.id.tvScore);
                holder.tvTime = view.findViewById(R.id.tvTime);
                holder.tvDate = view.findViewById(R.id.tvDate);
                view.setTag(holder);
            } else {
                holder = (ViewHolder) view.getTag();
            }

            LeaderboardEntry entry = getItem(position);
            int rank = position + 1;

            // Set rank with medal for top 3
            String rankText = String.valueOf(rank);
            if (rank == 1) {
                holder.tvRank.setText("🥇");
                holder.tvRank.setTextSize(20);
            } else if (rank == 2) {
                holder.tvRank.setText("🥈");
                holder.tvRank.setTextSize(20);
            } else if (rank == 3) {
                holder.tvRank.setText("🥉");
                holder.tvRank.setTextSize(20);
            } else {
                holder.tvRank.setText(rankText);
                holder.tvRank.setTextSize(16);
            }

            // Set player name
            holder.tvName.setText(entry.name);

            // Set score with points label
            holder.tvScore.setText(entry.score + "pts");

            // Set time
            holder.tvTime.setText(entry.timeSeconds + "s");

            // Set date (format it nicely)
            try {
                SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
                SimpleDateFormat outputFormat = new SimpleDateFormat("MMM dd", Locale.getDefault());
                Date date = inputFormat.parse(entry.date);
                holder.tvDate.setText(date != null ? outputFormat.format(date) : "");
            } catch (Exception e) {
                holder.tvDate.setText("");
            }

            // Style based on rank
            styleViewByRank(view, holder, rank);

            return view;
        }

        private void styleViewByRank(View view, ViewHolder holder, int rank) {
            if (rank <= 3) {
                // Top 3 - special styling
                view.setBackgroundColor(ContextCompat.getColor(LeaderboardActivity.this, android.R.color.white));
                holder.tvName.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.primary_text));
                holder.tvScore.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.primary_button));
                holder.tvTime.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.accent_color));
                holder.tvDate.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.secondary_text));
                holder.tvRank.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.primary_text));

                // Bold text for top 3
                holder.tvName.setTypeface(null, android.graphics.Typeface.BOLD);
                holder.tvScore.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                // Regular styling
                if (rank % 2 == 0) {
                    view.setBackgroundColor(ContextCompat.getColor(LeaderboardActivity.this, android.R.color.white));
                } else {
                    view.setBackgroundColor(0xFFFAFAFA); // Very light gray
                }

                holder.tvName.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.primary_text));
                holder.tvScore.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.secondary_text));
                holder.tvTime.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.secondary_text));
                holder.tvDate.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.secondary_text));
                holder.tvRank.setTextColor(ContextCompat.getColor(LeaderboardActivity.this, R.color.secondary_text));

                // Normal text weight
                holder.tvName.setTypeface(null, android.graphics.Typeface.NORMAL);
                holder.tvScore.setTypeface(null, android.graphics.Typeface.NORMAL);
            }
        }
    }

    private static class ViewHolder {
        TextView tvRank, tvName, tvScore, tvTime, tvDate;
    }

    private static class LeaderboardEntry {
        String name;
        int score;
        int timeSeconds;
        String date;
        String word;
        int attempts;
    }
}