package com.example.audiwise;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;

public class GeminiHelper {

    private static final String API_KEY = "AIzaSyCqrmtRWd5hYtsEXCwbF0ISimHrazAZCrY";
    private static final String URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + API_KEY;

    private OkHttpClient client;
    private Handler mainHandler;

    public interface GeminiCallback {
        void onSuccess(List<MainActivity.QuizWord> newWords);
        void onError(String error);
    }

    public GeminiHelper() {
        client = new OkHttpClient();
        mainHandler = new Handler(Looper.getMainLooper());
    }

    public void fetchNewWords(String difficulty, List<String> existingWords, GeminiCallback callback) {
        // We tell AI: "Here are words I already have, give me 5 NEW ones."
        String avoidStr = existingWords.size() > 20 ? "Avoid these: " + existingWords.subList(0, 20) : "";

        String promptText = "Generate 5 UNIQUE spelling words for " + difficulty + " difficulty. " +
                "Format exactly as: WORD|HINT. " +
                "Do not use markdown. " + avoidStr;

        JSONObject jsonBody = new JSONObject();
        try {
            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("text", promptText));
            JSONArray contents = new JSONArray();
            contents.put(new JSONObject().put("parts", parts));
            jsonBody.put("contents", contents);
        } catch (Exception e) {
            return; // Fail silently
        }

        RequestBody body = RequestBody.create(jsonBody.toString(), MediaType.get("application/json; charset=utf-8"));
        Request request = new Request.Builder().url(URL).post(body).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                // Network failed? No problem, main game is already running on backup.
                postError(callback, "Offline Mode (Network)");
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (!response.isSuccessful()) {
                    postError(callback, "Offline Mode (API Limit)");
                    return;
                }

                try {
                    String responseData = response.body().string();
                    List<MainActivity.QuizWord> words = parseGeminiResponse(responseData);
                    mainHandler.post(() -> callback.onSuccess(words));
                } catch (Exception e) {
                    postError(callback, "Offline Mode (Parse Error)");
                }
            }
        });
    }

    private void postError(GeminiCallback callback, String msg) {
        mainHandler.post(() -> callback.onError(msg));
    }

    private List<MainActivity.QuizWord> parseGeminiResponse(String jsonStr) {
        List<MainActivity.QuizWord> resultList = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(jsonStr);
            JSONArray candidates = root.getJSONArray("candidates");
            JSONObject content = candidates.getJSONObject(0).getJSONObject("content");
            JSONArray parts = content.getJSONArray("parts");
            String text = parts.getJSONObject(0).getString("text");

            String[] lines = text.split("\n");
            for (String line : lines) {
                if (line.contains("|")) {
                    String[] partsSplit = line.split("\\|");
                    if (partsSplit.length >= 2) {
                        String w = partsSplit[0].trim().toUpperCase().replaceAll("[^A-Z]", "");
                        String h = partsSplit[1].trim();
                        if (w.length() > 2) {
                            resultList.add(new MainActivity.QuizWord(w, h));
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e("Gemini", "Parse error", e);
        }
        return resultList;
    }
}