
package com.inkvoice.ai;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.RecognitionListener;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.RotateAnimation;
import android.widget.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {

    private static final int REQ_AUDIO = 77;

    private final int BG = Color.rgb(20, 25, 29);
    private final int CARD = Color.rgb(34, 42, 46);
    private final int GOLD = Color.rgb(220, 178, 91);
    private final int TEAL = Color.rgb(34, 190, 160);
    private final int WHITE = Color.rgb(245, 244, 238);
    private final int GREY = Color.rgb(165, 174, 176);

    private String mode = "General Notes";
    private String page = "Dashboard";

    private EditText topicInput, notesInput;
    private TextView status, pen;
    private LinearLayout content;

    private MediaPlayer player;
    private SpeechRecognizer speechRecognizer;

    private boolean recording = false;
    private boolean lightTheme = false;
    private boolean listening = false;
    private boolean updatingSpeechText = false;

    private String speechBaseText = "";
    private String latestPartial = "";
    private String lastCommittedPhrase = "";
    private long lastCommittedTime = 0;

    private final Handler speechHandler = new Handler(Looper.getMainLooper());
    private final Handler autosaveHandler = new Handler(Looper.getMainLooper());

    private Runnable restartSpeechRunnable;
    private Runnable autosaveRunnable;

    private int consecutiveSpeechErrors = 0;

    private android.content.SharedPreferences prefs;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        prefs = getSharedPreferences("inkvoice_notes", MODE_PRIVATE);

        showDashboard();

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
        }
    }

    private int dp(float v) {
        return (int)(v * getResources().getDisplayMetrics().density);
    }

    private int background() {
        return lightTheme ? Color.rgb(246, 243, 235) : BG;
    }

    private int cardColor() {
        return lightTheme ? Color.WHITE : CARD;
    }

    private int mainText() {
        return lightTheme ? Color.rgb(38, 43, 43) : WHITE;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(dp(2), dp(5), dp(2), dp(5));
        return t;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.rgb(25, 31, 32));
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(shape(GOLD, 14));
        b.setPadding(dp(8), dp(8), dp(8), dp(8));
        return b;
    }

    private void addButton(LinearLayout box, String label, Runnable action) {
        Button b = button(label);
        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1, dp(52));
        p.setMargins(0, dp(5), 0, dp(5));
        box.addView(b, p);
        b.setOnClickListener(v -> action.run());
    }

    private void addCard(LinearLayout box, String title,
                         String description, Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(12), dp(15), dp(12));
        card.setBackground(shape(cardColor(), 18));

        card.addView(text(title, 18, GOLD, true));
        card.addView(text(description, 13, mainText(), false));

        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(7), 0, dp(7));
        box.addView(card, p);

        card.setOnClickListener(v -> action.run());
    }

    private void startPage(String title) {
        autosaveDraft();
        stopSpeech();
        page = title;

        ScrollView scroll = new ScrollView(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(15), dp(18), dp(25));
        root.setBackgroundColor(background());

        scroll.addView(root);

        root.addView(text("✒  INKVOICE AI", 14, GOLD, true));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button back = button("‹ Back");
        header.addView(back);
        back.setOnClickListener(v -> showDashboard());

        TextView heading = text(title, 23, mainText(), true);
        heading.setPadding(dp(12), dp(5), 0, dp(5));
        header.addView(heading);

        root.addView(header);

        View line = new View(this);
        line.setBackgroundColor(GOLD);
        root.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(12), 0, 0);

        root.addView(content);

        setContentView(scroll);
    }

    private void showDashboard() {
        startPage("Dashboard");

        content.addView(text(
            "Your voice. Your words.", 24, mainText(), true));

        content.addView(text(
            "A smarter notebook for every moment.",
            14, GREY, false));

        content.addView(space(12));

        addCard(content, "✎  General Notes",
            "Meetings, lectures, ideas and everyday notes.",
            () -> openNotebook("General Notes"));

        addCard(content, "✦  Church Mode",
            "Sermons, preaching and church messages.",
            () -> openNotebook("Church Mode"));

        content.addView(space(10));
        content.addView(text("YOUR WORKSPACE", 13, GOLD, true));

        addCard(content, "▤  My Notebooks",
            "Open and organise your saved notes.",
            () -> showNotebooks());

        addCard(content, "⌕  Search by Topic",
            "Find saved sermons and notes by topic, Bible reference or words.",
            () -> showTopicSearch());

        addCard(content, "♫  Recordings",
            "Listen to your saved audio recordings.",
            () -> showRecordings());

        addCard(content, "⬇  Downloads",
            "Find your exported PDF and Excel-compatible files.",
            () -> showDownloads());

        addCard(content, "◷  History",
            "Review your previous saved notes.",
            () -> showHistory());

        addCard(content, "✧  AI Writing Assistant",
            "Your space for improving and organising writing.",
            () -> showAssistant());

        addCard(content, "⚙  Settings",
            "Appearance and app preferences.",
            () -> showSettings());

        content.addView(space(12));

        TextView footer = text(
            "INKVOICE AI  •  YOUR INTELLIGENT NOTEBOOK",
            11, GOLD, true);

        footer.setGravity(Gravity.CENTER);
        content.addView(footer);
    }

    private View space(int height) {
        View v = new View(this);
        v.setLayoutParams(
            new LinearLayout.LayoutParams(1, dp(height)));
        return v;
    }

    private String draftKey() {
        return "draft_" + mode.replace(" ", "_");
    }

    private void openNotebook(String selectedMode) {
        mode = selectedMode;
        startPage(selectedMode);

        content.addView(text(
            selectedMode.equals("Church Mode")
                ? "Your Sermon Notebook"
                : "Your Personal Notebook",
            19, GOLD, true));

        if (selectedMode.equals("Church Mode")) {
            addButton(content, "⌕ Search previous sermons by topic",
                () -> showTopicSearch());
        }

        topicInput = new EditText(this);
        topicInput.setSingleLine(true);
        topicInput.setHint("Enter notebook topic");
        topicInput.setTextColor(mainText());
        topicInput.setHintTextColor(GREY);
        topicInput.setBackground(shape(cardColor(), 12));
        topicInput.setPadding(dp(12), dp(10), dp(12), dp(10));

        content.addView(topicInput);

        String savedTopic = prefs.getString(
            draftKey() + "_topic", "");

        topicInput.setText(savedTopic);

        addButton(content, "+ New topic",
            () -> createNewTopic());

        notesInput = new EditText(this);
        notesInput.setMinLines(9);
        notesInput.setGravity(Gravity.TOP);
        notesInput.setTextColor(mainText());
        notesInput.setHintTextColor(GREY);
        notesInput.setHint(
            "Your notes and recognised speech will appear here...");
        notesInput.setBackground(shape(cardColor(), 14));
        notesInput.setPadding(
            dp(13), dp(13), dp(13), dp(13));

        content.addView(notesInput,
            new LinearLayout.LayoutParams(-1, dp(210)));

        String savedDraft = prefs.getString(draftKey(), "");
        notesInput.setText(savedDraft);

        speechBaseText = savedDraft;
        latestPartial = "";

        addAutosaveListeners();

        pen = text("✒  AI pen ready", 16, TEAL, true);
        content.addView(pen);

        status = text("Ready • " + mode, 13, TEAL, true);
        content.addView(status);

        addButton(content, "Start speech-to-text",
            () -> startSpeech());

        addButton(content, "Stop transcription",
            () -> stopSpeech());

        addButton(content, "Save notebook",
            () -> saveNote());

        content.addView(space(12));
        content.addView(text("DOWNLOAD AND EXPORT", 16, GOLD, true));

        addButton(content, "Export notebook as PDF",
            () -> exportPdf());

        addButton(content, "Export notebook for Excel (CSV)",
            () -> exportCsv());

        content.addView(space(15));
        content.addView(text("AUDIO RECORDING", 16, GOLD, true));

        addButton(content, "● Start audio recording",
            () -> startRecording());

        addButton(content, "■ Stop and save recording",
            () -> stopRecording());

        addButton(content, "View saved recordings",
            () -> showRecordings());

        content.addView(text(
            "Note: Android phones may not allow speech recognition and "
            + "a separate recorder to use the microphone at the same time. "
            + "We will test this on your phone.",
            12, GREY, false));
    }

    private void addAutosaveListeners() {
        if (notesInput != null) {
            notesInput.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(
                        CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(
                        CharSequence s, int start, int before, int count) {

                    if (!updatingSpeechText && listening) {
                        speechBaseText = s.toString();
                        latestPartial = "";
                    }

                    scheduleAutosave();
                }

                @Override
                public void afterTextChanged(Editable e) {}
            });
        }

        if (topicInput != null) {
            topicInput.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(
                        CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(
                        CharSequence s, int start, int before, int count) {
                    scheduleAutosave();
                }

                @Override
                public void afterTextChanged(Editable e) {}
            });
        }
    }

    private void scheduleAutosave() {
        if (autosaveRunnable != null) {
            autosaveHandler.removeCallbacks(autosaveRunnable);
        }

        autosaveRunnable = () -> autosaveDraft();

        autosaveHandler.postDelayed(autosaveRunnable, 700);
    }

    private void autosaveDraft() {
        if (prefs == null || notesInput == null) return;

        String body = notesInput.getText().toString();
        String topic = topicInput == null
            ? "" : topicInput.getText().toString();

        prefs.edit()
            .putString(draftKey(), body)
            .putString(draftKey() + "_topic", topic)
            .apply();
    }

    private void createNewTopic() {
        if (notesInput != null) {
            String current = notesInput.getText().toString();

            String marker = (current.isEmpty() ? "" : "\n\n")
                    + "— NEW TOPIC —\n";

            notesInput.append(marker);

            if (listening) {
                speechBaseText = notesInput.getText().toString();
                latestPartial = "";
            }
        }

        if (topicInput != null) {
            topicInput.setText("");
            topicInput.requestFocus();
        }

        scheduleAutosave();

        if (status != null) {
            status.setText("New topic started");
        }
    }

    private void showNotebooks() {
        startPage("My Notebooks");

        content.addView(text(
            "Your saved notebook entries are stored on this phone.",
            14, GREY, false));

        showSavedNotes(content);
    }

    private void showHistory() {
        startPage("History");

        content.addView(text(
            "Your previous saved notes.",
            14, GREY, false));

        showSavedNotes(content);
    }

    private void showTopicSearch() {
        startPage("Search by Topic");

        content.addView(text(
            "Search saved sermons and notebooks by topic, Bible reference or any words in the notes.",
            14, GREY, false));

        EditText searchBox = new EditText(this);
        searchBox.setSingleLine(true);
        searchBox.setHint("e.g. Living in Abundance or Deuteronomy 28");
        searchBox.setTextColor(mainText());
        searchBox.setHintTextColor(GREY);
        searchBox.setBackground(shape(cardColor(), 12));
        searchBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        content.addView(searchBox);

        TextView count = text("Enter a topic, scripture or keyword to search.",
            13, TEAL, false);
        content.addView(count);

        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);

        Runnable refreshResults = () -> {
            String query = searchBox.getText().toString()
                .trim().toLowerCase(Locale.ROOT);
            results.removeAllViews();

            if (query.isEmpty()) {
                count.setText("Enter a topic, scripture or keyword to search.");
                return;
            }

            Map<String, ?> all = prefs.getAll();
            ArrayList<String> keys = new ArrayList<>();
            for (String key : all.keySet()) {
                if (key.startsWith("note_")) keys.add(key);
            }
            Collections.sort(keys, Collections.reverseOrder());

            int matches = 0;
            for (String key : keys) {
                Object raw = all.get(key);
                if (!(raw instanceof String)) continue;
                String saved = (String) raw;
                if (!saved.toLowerCase(Locale.ROOT).contains(query)) continue;

                String topicValue = extractSavedField(saved, "TOPIC:");
                String modeValue = extractSavedField(saved, "MODE:");
                final String foundTopic = topicValue.isEmpty()
                    ? "Untitled topic" : topicValue;
                final String foundMode = modeValue.isEmpty()
                    ? "Notebook" : modeValue;

                final String savedCopy = saved;
                String description = foundMode + " • Tap to open saved notes";
                addCard(results, foundTopic, description, () -> {
                    startPage(foundTopic);
                    content.addView(text(foundMode, 13, TEAL, true));
                    TextView savedText = text(savedCopy, 15, mainText(), false);
                    content.addView(savedText);
                    addButton(content, "Export this result as PDF", () -> {
                        try {
                            String filename = ExportManager.exportPdf(
                                this, "InkVoice AI Notebook", foundTopic,
                                foundMode, savedCopy);
                            toast("PDF saved: " + filename);
                        } catch (Exception e) {
                            toast("PDF export failed: " + e.getMessage());
                        }
                    });
                });
                matches++;
            }

            count.setText(matches + (matches == 1
                ? " matching saved notebook"
                : " matching saved notebooks"));
            if (matches == 0) {
                results.addView(text(
                    "No saved notes matched. Save the notebook first, then search again.",
                    14, GREY, false));
            }
        };

        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start,
                    int countBefore, int after) {}
            @Override public void onTextChanged(CharSequence s, int start,
                    int before, int countAfter) { refreshResults.run(); }
            @Override public void afterTextChanged(Editable e) {}
        });
    }

    private String extractSavedField(String saved, String field) {
        if (saved == null) return "";
        String[] lines = saved.split("\\n");
        for (String line : lines) {
            if (line.startsWith(field)) {
                return line.substring(field.length()).trim();
            }
        }
        return "";
    }

    private void showSavedNotes(LinearLayout box) {
        Map<String, ?> all = prefs.getAll();
        boolean found = false;

        for (String key : all.keySet()) {
            if (key.startsWith("note_")) {
                found = true;

                String value = prefs.getString(key, "");

                addCard(box, "Saved notebook", value, () -> {
                    startPage("Saved Note");

                    TextView saved = text(
                        value, 15, mainText(), false);

                    content.addView(saved);
                });
            }
        }

        if (!found) {
            box.addView(text(
                "No saved notebooks yet.", 14, GREY, false));
        }
    }

    private void showRecordings() {
        startPage("Recordings");

        content.addView(text(
            "Your saved audio files.", 14, GREY, false));

        File base = getExternalFilesDir(null);
        File dir = base == null
            ? null : new File(base, "recordings");

        File[] files = dir == null ? null : dir.listFiles();

        if (files == null || files.length == 0) {
            content.addView(text(
                "No recordings saved yet.", 14, GREY, false));
            return;
        }

        Arrays.sort(files,
            (a, b) -> Long.compare(
                b.lastModified(), a.lastModified()));

        for (File f : files) {
            if (f.isFile() && f.getName().endsWith(".m4a")) {
                addCard(content, f.getName(),
                    "Saved audio recording",
                    () -> playFile(f));
            }
        }
    }

    private void showDownloads() {
        startPage("Downloads");

        content.addView(text(
            "Your exported InkVoice AI documents.",
            14, GREY, false));

        if (Build.VERSION.SDK_INT >= 29) {
            showModernDownloads();
        } else {
            showOlderDownloads();
        }
    }

    private void showModernDownloads() {
        Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;

        String[] projection = {
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.RELATIVE_PATH
        };

        String selection =
            MediaStore.Downloads.RELATIVE_PATH + " LIKE ?";

        String[] args = {"%InkVoice AI%"};

        boolean found = false;

        try (Cursor cursor = getContentResolver().query(
                collection, projection, selection, args,
                MediaStore.Downloads.DATE_ADDED + " DESC")) {

            if (cursor != null) {
                int idColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.Downloads._ID);

                int nameColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.Downloads.DISPLAY_NAME);

                while (cursor.moveToNext()) {
                    found = true;

                    long id = cursor.getLong(idColumn);
                    String name = cursor.getString(nameColumn);

                    Uri fileUri = ContentUris.withAppendedId(
                        collection, id);

                    addCard(content, name,
                        "Tap to open this exported document",
                        () -> openExportedFile(fileUri, name));
                }
            }
        } catch (Exception e) {
            content.addView(text(
                "Could not load Downloads. You can still find files "
                + "in your phone's Downloads folder.",
                13, GREY, false));
        }

        if (!found) {
            content.addView(text(
                "No exported files found yet. Open a notebook and "
                + "export it as PDF or CSV.",
                14, GREY, false));
        }
    }

    private void showOlderDownloads() {
        File folder = new File(
            Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS),
            "InkVoice AI");

        File[] files = folder.listFiles();

        if (files == null || files.length == 0) {
            content.addView(text(
                "No exported files found yet.",
                14, GREY, false));
            return;
        }

        for (File f : files) {
            addCard(content, f.getName(),
                "Tap to open exported file",
                () -> openExportedFile(Uri.fromFile(f), f.getName()));
        }
    }

    private void openExportedFile(Uri uri, String name) {
        try {
            String mime = name.toLowerCase(Locale.ROOT).endsWith(".pdf")
                ? "application/pdf" : "text/csv";

            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            startActivity(intent);
        } catch (Exception e) {
            toast("No suitable app found to open this file.");
        }
    }

    private void exportPdf() {
        if (notesInput == null) return;

        autosaveDraft();

        String body = notesInput.getText().toString().trim();

        if (body.isEmpty()) {
            toast("Write or dictate some notes first.");
            return;
        }

        String topic = topicInput.getText().toString().trim();

        if (topic.isEmpty()) topic = "Untitled topic";

        try {
            String filename = ExportManager.exportPdf(
                this, "InkVoice AI Notebook",
                topic, mode, body);

            toast("PDF saved: " + filename);
        } catch (Exception e) {
            toast("PDF export failed: " + e.getMessage());
        }
    }

    private void exportCsv() {
        if (notesInput == null) return;

        autosaveDraft();

        String body = notesInput.getText().toString().trim();

        if (body.isEmpty()) {
            toast("Write or dictate some notes first.");
            return;
        }

        String topic = topicInput.getText().toString().trim();

        if (topic.isEmpty()) topic = "Untitled topic";

        try {
            String filename = ExportManager.exportCsv(
                this, "InkVoice AI Notebook",
                topic, mode, body);

            toast("Excel-compatible CSV saved: " + filename);
        } catch (Exception e) {
            toast("Excel export failed: " + e.getMessage());
        }
    }

    private void showAssistant() {
        startPage("AI Writing Assistant");

        content.addView(text(
            "Writing workspace", 19, GOLD, true));

        EditText writing = new EditText(this);
        writing.setMinLines(8);
        writing.setGravity(Gravity.TOP);
        writing.setHint("Paste or write text here...");
        writing.setTextColor(mainText());
        writing.setHintTextColor(GREY);
        writing.setBackground(shape(cardColor(), 14));
        writing.setPadding(dp(12), dp(12), dp(12), dp(12));

        content.addView(writing);

        addButton(content, "Copy text", () -> {
            android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager)
                getSystemService(CLIPBOARD_SERVICE);

            clipboard.setPrimaryClip(
                android.content.ClipData.newPlainText(
                    "InkVoice text",
                    writing.getText().toString()));

            toast("Text copied");
        });

        content.addView(text(
            "AI rewriting and summarising will be added in a later development stage.",
            13, GREY, false));
    }

    private void showSettings() {
        startPage("Settings");

        content.addView(text(
            "Appearance", 18, GOLD, true));

        addButton(content,
            lightTheme ? "Switch to Dark Theme" : "Switch to Light Theme",
            () -> {
                lightTheme = !lightTheme;
                showSettings();
            });

        content.addView(text(
            "Audio files are stored locally in the app.",
            14, GREY, false));

        content.addView(text(
            "Account registration, cloud backup and Premium subscriptions "
            + "will be developed separately.",
            13, GREY, false));
    }

    private void startSpeech() {
        if (notesInput == null) {
            toast("Open a notebook first");
            return;
        }

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            return;
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.setText("Speech recognition unavailable");
            toast("Please check that Android speech recognition is installed");
            return;
        }

        stopSpeech();

        speechBaseText = notesInput.getText().toString();
        latestPartial = "";
        consecutiveSpeechErrors = 0;
        lastCommittedPhrase = "";
        lastCommittedTime = 0;
        listening = true;

        try {
            speechRecognizer =
                SpeechRecognizer.createSpeechRecognizer(this);

            speechRecognizer.setRecognitionListener(
                new RecognitionListener() {

                @Override
                public void onReadyForSpeech(Bundle b) {
                    if (status != null) {
                        status.setText("Listening • " + mode);
                    }
                    animatePen();
                }

                @Override
                public void onBeginningOfSpeech() {
                    if (pen != null) {
                        pen.setText("✒  Writing as you speak...");
                    }
                }

                @Override public void onRmsChanged(float r) {}
                @Override public void onBufferReceived(byte[] b) {}

                @Override
                public void onEndOfSpeech() {
                    if (status != null) {
                        status.setText("Processing speech...");
                    }
                }

                @Override
                public void onError(int error) {
                    if (!listening) return;

                    if (pen != null) {
                        pen.clearAnimation();
                        pen.setText("✒  Waiting for speech...");
                    }

                    if (error == SpeechRecognizer.ERROR_NO_MATCH
                            || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                            || error == SpeechRecognizer.ERROR_NETWORK
                            || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                            || error == SpeechRecognizer.ERROR_SERVER
                            || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                            || error == SpeechRecognizer.ERROR_CLIENT) {

                        consecutiveSpeechErrors++;

                        if (status != null) {
                            status.setText(
                                "Waiting for clear speech. Listening again...");
                        }

                        scheduleSpeechRestart(
                            consecutiveSpeechErrors > 3 ? 2200 : 1200);

                    } else {
                        listening = false;

                        if (status != null) {
                            status.setText(
                                "Speech stopped (error " + error + ").");
                        }

                        if (pen != null) {
                            pen.setText("✒  AI pen ready");
                        }
                    }
                }

                @Override
                public void onResults(Bundle b) {
                    if (!listening) return;

                    consecutiveSpeechErrors = 0;
                    commitSpeechResult(b);

                    if (status != null) {
                        status.setText("Listening • " + mode);
                    }

                    scheduleSpeechRestart(700);
                }

                @Override
                public void onPartialResults(Bundle b) {
                    if (!listening) return;
                    showPartialResult(b);
                }

                @Override public void onEvent(int t, Bundle b) {}
            });

            startListeningRequest();

        } catch (Exception e) {
            listening = false;

            if (status != null) {
                status.setText("Could not start speech recognition");
            }

            toast("Speech recognition could not start: " + e.getMessage());
        }
    }

    private Intent createSpeechIntent() {
        Intent i = new Intent(
            RecognizerIntent.ACTION_RECOGNIZE_SPEECH);

        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);

        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);

        return i;
    }

    private void startListeningRequest() {
        if (!listening || speechRecognizer == null) return;

        try {
            speechRecognizer.startListening(createSpeechIntent());
        } catch (Exception e) {
            scheduleSpeechRestart(1800);
        }
    }

    private void scheduleSpeechRestart(long delayMs) {
        if (!listening) return;

        if (restartSpeechRunnable != null) {
            speechHandler.removeCallbacks(restartSpeechRunnable);
        }

        restartSpeechRunnable = () -> {
            restartSpeechRunnable = null;
            startListeningRequest();
        };

        speechHandler.postDelayed(restartSpeechRunnable, delayMs);
    }

    private String getRecognizedPhrase(Bundle b) {
        if (b == null) return "";

        ArrayList<String> results = b.getStringArrayList(
            SpeechRecognizer.RESULTS_RECOGNITION);

        if (results == null || results.isEmpty()
                || results.get(0) == null) {
            return "";
        }

        return results.get(0).trim();
    }

    private void setSpeechText(String value) {
        if (notesInput == null) return;

        updatingSpeechText = true;

        notesInput.setText(value);
        notesInput.setSelection(notesInput.getText().length());

        updatingSpeechText = false;

        scheduleAutosave();
    }

    private void showPartialResult(Bundle b) {
        String phrase = getRecognizedPhrase(b);

        if (phrase.isEmpty() || notesInput == null) return;

        latestPartial = phrase;

        String display = speechBaseText;

        if (!display.isEmpty()) display += " ";

        display += latestPartial;

        setSpeechText(display);

        if (pen != null) {
            pen.setText("✒  Writing: " + phrase);
            animatePen();
        }
    }

    private void commitSpeechResult(Bundle b) {
        String phrase = getRecognizedPhrase(b);

        if (notesInput == null || phrase.isEmpty()) {
            latestPartial = "";
            return;
        }

        String command = phrase.trim()
            .toLowerCase(Locale.ROOT)
            .replaceAll("[.!?,]+$", "");

        if (command.equals("new topic")) {
            String updated = speechBaseText;

            if (!updated.isEmpty()) updated += "\n\n";

            updated += "— NEW TOPIC —\n";

            speechBaseText = updated;
            latestPartial = "";

            setSpeechText(speechBaseText);

            if (topicInput != null) {
                topicInput.setText("");
            }

            if (status != null) {
                status.setText("New topic detected");
            }

            if (pen != null) {
                pen.setText("✒  New topic started");
            }

            return;
        }

        long now = System.currentTimeMillis();

        if (phrase.equalsIgnoreCase(lastCommittedPhrase)
                && now - lastCommittedTime < 4000) {
            latestPartial = "";
            setSpeechText(speechBaseText);
            return;
        }

        lastCommittedPhrase = phrase;
        lastCommittedTime = now;

        if (!speechBaseText.isEmpty()
                && !Character.isWhitespace(
                    speechBaseText.charAt(speechBaseText.length() - 1))) {
            speechBaseText += " ";
        }

        speechBaseText += phrase;
        latestPartial = "";

        setSpeechText(speechBaseText);

        if (pen != null) {
            pen.setText("✒  Words added to notebook");
            pen.clearAnimation();
        }
    }

    private void animatePen() {
        if (pen == null) return;

        pen.clearAnimation();

        RotateAnimation a = new RotateAnimation(
            -8, 8,
            Animation.RELATIVE_TO_SELF, .5f,
            Animation.RELATIVE_TO_SELF, .5f);

        a.setDuration(280);
        a.setRepeatMode(Animation.REVERSE);
        a.setRepeatCount(Animation.INFINITE);

        pen.startAnimation(a);
    }

    private void stopSpeech() {
        listening = false;

        if (restartSpeechRunnable != null) {
            speechHandler.removeCallbacks(restartSpeechRunnable);
            restartSpeechRunnable = null;
        }

        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
                speechRecognizer.destroy();
            } catch (Exception ignored) {}

            speechRecognizer = null;
        }

        latestPartial = "";

        if (pen != null) {
            pen.clearAnimation();
            pen.setText("✒  AI pen ready");
        }
    }

    private void saveNote() {
        if (notesInput == null) return;

        autosaveDraft();

        String body = notesInput.getText().toString().trim();

        if (body.isEmpty()) {
            toast("There are no notes to save yet");
            return;
        }

        String topic = topicInput.getText().toString().trim();

        if (topic.isEmpty()) topic = "Untitled topic";

        String key = "note_" + System.currentTimeMillis();

        prefs.edit().putString(key,
            "MODE: " + mode + "\nTOPIC: " + topic
            + "\n\n" + body).apply();

        toast("Notebook saved on this phone");
    }

    // Recording remains handled by RecordingService.
    private void startRecording() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            return;
        }

        try {
            Intent serviceIntent =
                new Intent(this, RecordingService.class);

            serviceIntent.setAction(RecordingService.ACTION_START);

            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }

            recording = true;

            if (status != null) {
                status.setText("Recording audio • " + mode);
            }

            toast("Recording service started");

        } catch (Exception e) {
            recording = false;
            toast("Could not start recording: " + e.getMessage());
        }
    }

    private void stopRecording() {
        Intent serviceIntent =
            new Intent(this, RecordingService.class);

        serviceIntent.setAction(RecordingService.ACTION_STOP);

        try {
            startService(serviceIntent);
        } catch (Exception e) {
            toast("Could not stop recording: " + e.getMessage());
        }

        recording = false;

        if (status != null) {
            status.setText("Ready • " + mode);
        }

        toast("Recording stop requested");
    }

    private void playFile(File f) {
        try {
            if (player != null) {
                player.release();
                player = null;
            }

            player = new MediaPlayer();
            player.setDataSource(f.getAbsolutePath());

            player.setOnPreparedListener(mp -> {
                mp.start();
                toast("Playing recording");
            });

            player.setOnCompletionListener(mp -> {
                mp.release();
                player = null;
            });

            player.prepareAsync();

        } catch (Exception e) {
            toast("Could not play recording");
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onBackPressed() {
        if (!page.equals("Dashboard")) {
            showDashboard();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        // Keep RecordingService running when this Activity closes.
        autosaveDraft();
        stopSpeech();

        if (autosaveRunnable != null) {
            autosaveHandler.removeCallbacks(autosaveRunnable);
            autosaveRunnable = null;
        }

        if (player != null) {
            try {
                player.release();
            } catch (Exception ignored) {}

            player = null;
        }

        super.onDestroy();
    }
}
