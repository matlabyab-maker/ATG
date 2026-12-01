package com.atg.explorer;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.Intent;
import android.content.ClipData;
import android.net.Uri;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.widget.*;
import androidx.documentfile.provider.DocumentFile;
import org.json.JSONArray;
import org.json.JSONObject;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_FOLDER = 41;
    private static final String KEY_ALIAS = "ATG_GITHUB_TOKEN_KEY";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout root, activeContainer, fileList, remoteList, repositoryList;
    private ScrollView mainScroll, repositoryScroll;
    private View editorOriginalParent;
    private int editorOriginalIndex = -1;
    private LinearLayout.LayoutParams editorOriginalParams;
    private boolean allViewMode = false;
    private EditText tokenInput, repoInput, branchInput, messageInput;
    private EditText remotePathInput, searchInput, repositorySearchInput, editorInput, findInput, replaceInput, anchorInput, snippetInput;
    private TextView folderLabel, statusLabel, remoteFileLabel, infoLabel, activityLamp, lineNumbers;
    private final android.os.Handler uiHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private CheckBox selectAll, selectAllRepositories;
    private Spinner repositorySortSpinner, resultSortSpinner;
    private ArrayList<String> lastSearchResults = new ArrayList<>();
    private DocumentFile selectedFolder;
    private final ArrayList<FileEntry> entries = new ArrayList<>();
    private final HashSet<String> selectedPaths = new HashSet<>();
    private final HashMap<String, CheckBox> rowChecks = new HashMap<>();
    private final ArrayList<String> remotePaths = new ArrayList<>();
    private final ArrayList<RepositoryEntry> repositories = new ArrayList<>();
    private final HashSet<String> selectedRepositories = new HashSet<>();
    private final HashMap<String, CheckBox> repositoryChecks = new HashMap<>();
    private String openedRemotePath = "";
    private String openedRemoteSha = "";

    private static class FileEntry {
        DocumentFile file; String path;
        FileEntry(DocumentFile f, String p) { file = f; path = p; }
    }
    private static class RepositoryEntry {
        String fullName, visibility, defaultBranch;
        RepositoryEntry(String fullName, String visibility, String defaultBranch) {
            this.fullName = fullName; this.visibility = visibility; this.defaultBranch = defaultBranch;
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        String saved = decryptToken();
        if (saved != null) tokenInput.setText(saved);
        handleIncomingIntent(getIntent());
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent); handleIncomingIntent(intent);
    }
    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)) {
            CharSequence shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (shared != null && editorInput != null) { editorInput.setText(shared.toString()); status("Shared text received in ATG editor."); }
            Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (uri != null) receiveSharedUri(uri);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> uris = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (uris != null) status("Received " + uris.size() + " shared file(s). Use the import folder/file picker to add them to the project.");
        } else if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) receiveSharedUri(intent.getData());
    }
    private void receiveSharedUri(Uri uri) {
        try {
            String name = "shared-file";
            android.database.Cursor c = getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null) { try { if (c.moveToFirst()) name = c.getString(0); } finally { c.close(); } }
            status("Received file: " + name + ". Choose a project folder and import it to upload.");
        } catch (Exception e) { status("Could not read shared file: " + safeMessage(e)); }
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        mainScroll = scroll;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(16, 16, 16, 24);
        root.setBackgroundColor(0xFFF2F3F5);
        scroll.addView(root);
        setContentView(scroll);

        LinearLayout topStatus = new LinearLayout(this);
        topStatus.setOrientation(LinearLayout.HORIZONTAL);
        topStatus.setGravity(Gravity.CENTER_VERTICAL);
        activityLamp = label("●"); activityLamp.setTextSize(20); activityLamp.setTextColor(0xFF258BFF);
        topStatus.addView(activityLamp, new LinearLayout.LayoutParams(dp(28), dp(32)));
        TextView topCaption = label("ATG Activity"); topCaption.setTypeface(null, Typeface.BOLD);
        topStatus.addView(topCaption, new LinearLayout.LayoutParams(0, -2, 1));
        Button help = button("راهنمای برنامه");
        help.setOnClickListener(v -> showHelp());
        topStatus.addView(help);
        add(topStatus, 5);
        infoLabel = label("راهنما: مخزن را انتخاب کنید، فایل‌ها را بارگذاری و تغییرات را ثبت کنید.\nGuide: Select a repository, load files, then commit your changes.");
        infoLabel.setTextSize(12); infoLabel.setPadding(dp(10), dp(9), dp(10), dp(9));
        infoLabel.setBackgroundColor(0xFFEAF1FA); add(infoLabel, 8);

        TextView title = new TextView(this);
        title.setText("ATG  |  Android to GitHub");
        title.setTextSize(23); title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFF17243A); add(title, 8);
        TextView subtitle = new TextView(this);
        subtitle.setText("Repository Manager  •  Upload • Edit • Search • Delete");
        subtitle.setTextSize(13); subtitle.setTextColor(0xFF566273); add(subtitle, 6);
        Button globalDelete = button("DELETE");
        globalDelete.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFB42318));
        globalDelete.setOnClickListener(v -> {
            if (!selectedRepositories.isEmpty()) confirmRepositoryDeletion(false);
            else if (!openedRemotePath.isEmpty()) confirmDeleteRemote();
            else status("Select repository/repositories or open a remote file first.");
        });
        add(globalDelete, 6);
        beginCard("The Mgit Keys");
        LinearLayout mgitRow = new LinearLayout(this); mgitRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] mgitNames = {"Config", "Add Remote", "Delete Remote", "Pull", "Push", "Commit", "All To Stage"};
        for (String name : mgitNames) {
            Button key = button(name); key.setTextSize(10);
            key.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFFFE89A));
            key.setTextColor(0xFF493A00);
            LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(0, dp(34), 1);
            kp.setMargins(dp(1), 0, dp(1), 0); mgitRow.addView(key, kp);
            key.setOnClickListener(v -> runMgitAction(name));
        }
        add(mgitRow, 8); endCard();

        // One unified transfer card: token, target project, local files, loading and final commit.
        LinearLayout transferCard = new LinearLayout(this);
        transferCard.setOrientation(LinearLayout.VERTICAL);
        transferCard.setPadding(dp(12), dp(10), dp(12), dp(12));
        transferCard.setBackgroundColor(0xFFFFFFFF);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.bottomMargin = dp(14);
        root.addView(transferCard, cardParams);
        activeContainer = transferCard;

        section("GitHub Upload / Project Transfer");
        tokenInput = edit("Personal Access Token", true);
        tokenInput.setHint("github_pat_...");
        repoInput = edit("Repository: owner/repository", false);
        repoInput.setHint("username/project");
        branchInput = edit("Branch", false); branchInput.setText("main");
        messageInput = edit("Commit message", false); messageInput.setText("Update files with ATG");
        Button saveToken = button("Save Token Securely");
        saveToken.setOnClickListener(v -> {
            String token = tokenInput.getText().toString().trim();
            if (token.isEmpty()) { status("Enter a GitHub token first."); return; }
            try { encryptToken(token); status("Token encrypted and saved on this device."); }
            catch (Exception e) { status("Token save failed: " + safeMessage(e)); }
        });
        add(saveToken, 8);

        Button choose = button("Import / Choose Project Folder");
        choose.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, PICK_FOLDER);
        });
        add(choose, 6);
        folderLabel = label("No project folder selected"); add(folderLabel, 6);

        selectAll = new CheckBox(this); selectAll.setText("Select all project files");
        selectAll.setOnCheckedChangeListener((b, checked) -> {
            for (FileEntry e : entries) {
                if (checked) selectedPaths.add(e.path); else selectedPaths.remove(e.path);
                CheckBox cb = rowChecks.get(e.path); if (cb != null) cb.setChecked(checked);
            }
        });
        add(selectAll, 4);
        fileList = listBox(); add(fileList, 6);
        Button refreshLocal = button("Load / Refresh Project File List");
        refreshLocal.setOnClickListener(v -> { if (selectedFolder != null) scanFolder(); else status("Choose a project folder first."); });
        add(refreshLocal, 6);
        Button loadRemoteForTransfer = button("Load / Refresh GitHub Project Files");
        loadRemoteForTransfer.setOnClickListener(v -> loadRemoteFiles()); add(loadRemoteForTransfer, 6);
        Button upload = button("FINAL COMMIT  •  Upload Selected Files / Folder / Project");
        upload.setOnClickListener(v -> startUpload());
        upload.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF187A45));
        add(upload, 4);

        activeContainer = root;
        beginCard("Open Repository / Repository Operations");
        section("1. Repository Manager");
        Button refreshRepositories = button("Load / Refresh My Repositories");
        refreshRepositories.setOnClickListener(v -> loadRepositories()); add(refreshRepositories, 6);
        repositorySearchInput = edit("Search my repositories by name", false);
        Button searchRepositories = button("Search Repositories");
        searchRepositories.setOnClickListener(v -> filterRepositories()); add(searchRepositories, 6);
        repositorySortSpinner = sortSpinner(new String[]{"Name A-Z", "Name Z-A", "Public first", "Private first", "Default branch A-Z", "Default branch Z-A"});
        add(repositorySortSpinner, 6);
        repositorySortSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) { showRepositories(); }
            public void onNothingSelected(android.widget.AdapterView<?> p) {}
        });
        selectAllRepositories = new CheckBox(this);
        selectAllRepositories.setText("Select all listed repositories");
        selectAllRepositories.setOnCheckedChangeListener((b, checked) -> {
            for (RepositoryEntry r : repositories) {
                if (checked) selectedRepositories.add(r.fullName); else selectedRepositories.remove(r.fullName);
                CheckBox cb = repositoryChecks.get(r.fullName); if (cb != null) cb.setChecked(checked);
            }
        });
        add(selectAllRepositories, 4);
        LinearLayout repositoryActions = new LinearLayout(this);
        repositoryActions.setOrientation(LinearLayout.HORIZONTAL);
        Button copyRepositoryList = button("Copy Repository List");
        copyRepositoryList.setOnClickListener(v -> copyRepositoryNames(false));
        Button copySelectedRepositories = button("Copy Selected Names");
        copySelectedRepositories.setOnClickListener(v -> copyRepositoryNames(true));
        repositoryActions.addView(copyRepositoryList, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams selectedCopyParams = new LinearLayout.LayoutParams(0, -2, 1);
        selectedCopyParams.leftMargin = dp(6);
        repositoryActions.addView(copySelectedRepositories, selectedCopyParams);
        add(repositoryActions, 6);
        Button toggleRepositoryList = button("Hide / Show Repository List");
        toggleRepositoryList.setOnClickListener(v -> {
            if (repositoryScroll.getVisibility() == View.VISIBLE) {
                repositoryScroll.setVisibility(View.GONE);
                toggleRepositoryList.setText("Show Repository List");
            } else {
                repositoryScroll.setVisibility(View.VISIBLE);
                toggleRepositoryList.setText("Hide Repository List");
            }
        });
        add(toggleRepositoryList, 6);
        repositoryScroll = new ScrollView(this);
        repositoryScroll.setFillViewport(true);
        repositoryList = listBox();
        repositoryScroll.addView(repositoryList, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams repositoryScrollParams = new LinearLayout.LayoutParams(-1, dp(360));
        repositoryScrollParams.bottomMargin = dp(6);
        (activeContainer == null ? root : activeContainer).addView(repositoryScroll, repositoryScrollParams);
        Button deleteSelectedRepositories = button("Delete Selected Repository / Repositories");
        deleteSelectedRepositories.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFB42318));
        deleteSelectedRepositories.setOnClickListener(v -> confirmRepositoryDeletion(false)); add(deleteSelectedRepositories, 6);
        Button deleteAllRepositories = button("Delete ALL My Listed Repositories");
        deleteAllRepositories.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF8A1C13));
        deleteAllRepositories.setOnClickListener(v -> confirmRepositoryDeletion(true)); add(deleteAllRepositories, 6);
        TextView repositoryNote = label("Token settings: Repository access = All repositories; Metadata = Read-only; Administration = Read and write. For file upload/editing enable Contents = Read and write. This list includes repositories owned by your personal account.");
        repositoryNote.setTextSize(12); repositoryNote.setTextColor(0xFF667085); add(repositoryNote, 12);

        section("4. GitHub repository files");
        LinearLayout repoFileActions = new LinearLayout(this); repoFileActions.setOrientation(LinearLayout.HORIZONTAL);
        Button repoLoad = button("Load"), createFile = button("Create New File"), createFolder = button("Create New Folder");
        for (Button action : new Button[]{repoLoad, createFile, createFolder}) {
            action.setTextSize(10); action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFB9D8FF));
            action.setTextColor(0xFF17365F); repoFileActions.addView(action, new LinearLayout.LayoutParams(0, dp(38), 1));
        }
        repoLoad.setOnClickListener(v -> loadRemoteFiles());
        createFile.setOnClickListener(v -> createRepositoryItem(false));
        createFolder.setOnClickListener(v -> createRepositoryItem(true));
        add(repoFileActions, 6);
        remotePathInput = edit("Remote file path (example: app/src/MainActivity.java)", false);
        searchInput = edit("Search file names or code content", false);
        resultSortSpinner = sortSpinner(new String[]{"Path A-Z", "Path Z-A", "Extension A-Z", "Shortest path first", "Longest path first"});
        add(resultSortSpinner, 4);
        resultSortSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) { if (!lastSearchResults.isEmpty()) showRemotePaths(sortPaths(lastSearchResults, pos)); }
            public void onNothingSelected(android.widget.AdapterView<?> p) {}
        });
        Button search = button("Search Repository");
        search.setOnClickListener(v -> searchRepository()); add(search, 6);
        remoteFileLabel = label("Repository files are not loaded yet."); add(remoteFileLabel, 4);
        remoteList = listBox(); add(remoteList, 8);
        Button openRemote = button("Open Remote File");
        openRemote.setOnClickListener(v -> openRemoteFile()); add(openRemote, 8);

        section("5. Code editor and automatic changes");
        editorInput = multiline("Remote file content appears here. You can edit it.");
        editorInput.setMinLines(5); editorInput.setMaxLines(12);
        editorInput.setVerticalScrollBarEnabled(true);
        editorInput.setMovementMethod(new android.text.method.ScrollingMovementMethod());
        editorInput.setOnTouchListener((view, event) -> {
            if (view.getParent() != null) view.getParent().requestDisallowInterceptTouchEvent(true);
            if ((event.getAction() & android.view.MotionEvent.ACTION_MASK) == android.view.MotionEvent.ACTION_UP && view.getParent() != null) {
                view.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });
        LinearLayout editorFrame = new LinearLayout(this);
        editorFrame.setOrientation(LinearLayout.HORIZONTAL);
        editorFrame.setBackgroundColor(0xFFFFFFFF);
        lineNumbers = label("1"); lineNumbers.setTypeface(Typeface.MONOSPACE);
        lineNumbers.setTextColor(0xFF8993A3); lineNumbers.setGravity(Gravity.TOP | Gravity.RIGHT);
        lineNumbers.setPadding(dp(7), dp(10), dp(7), dp(10));
        editorFrame.addView(lineNumbers, new LinearLayout.LayoutParams(dp(38), -1));
        editorFrame.addView(editorInput, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams editorFrameParams = new LinearLayout.LayoutParams(-1, -2);
        editorFrameParams.bottomMargin = dp(4); activeContainer.addView(editorFrame, editorFrameParams);
        editorInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { updateLineNumbers(s); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        updateLineNumbers(editorInput.getText());
        Button allView = button("All View");
        allView.setOnClickListener(v -> enterAllViewMode());
        add(allView, 6);
        LinearLayout pasteRow = new LinearLayout(this);
        pasteRow.setOrientation(LinearLayout.HORIZONTAL);
        Button paste = button("Paste");
        paste.setOnClickListener(v -> pasteClipboard());
        Button copy = button("Copy");
        copy.setOnClickListener(v -> copyEditor());
        pasteRow.addView(paste, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1);
        cp.leftMargin = dp(8); pasteRow.addView(copy, cp); add(pasteRow, 8);

        findInput = edit("Find exact text in editor", false);
        replaceInput = edit("Replace with this text", false);
        Button replace = button("Replace Text in Editor");
        replace.setOnClickListener(v -> replaceText()); add(replace, 8);

        anchorInput = multiline("Exact anchor line: insert code after this text");
        add(anchorInput, 4);
        snippetInput = multiline("Code snippet to insert after the anchor");
        add(snippetInput, 4);
        Button insert = button("Insert Code After Anchor");
        insert.setOnClickListener(v -> insertCode()); add(insert, 8);

        Button saveRemote = button("Save / Replace Remote File + Commit");
        saveRemote.setOnClickListener(v -> saveRemoteFile()); add(saveRemote, 6);
        Button deleteRemote = button("Delete Remote File + Commit");
        deleteRemote.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFB42318));
        deleteRemote.setOnClickListener(v -> confirmDeleteRemote()); add(deleteRemote, 12);

        statusLabel = label("Ready."); statusLabel.setTextColor(0xFF14532D);
        statusLabel.setPadding(8, dp(10), 8, dp(10)); add(statusLabel, 8);
        TextView note = label("Security: token is encrypted with Android Keystore. ATG sends GitHub API requests only to api.github.com. Use a fine-grained token limited to this repository with Contents: Read and write. Deletions and replacements require confirmation or an explicit Save action.");
        note.setTextSize(12); note.setTextColor(0xFF667085); add(note, 8);
        endCard();
    }

    private LinearLayout beginCard(String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(8), dp(10), dp(10));
        card.setBackgroundColor(0xFFFFFFFF);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        root.addView(card, params);
        activeContainer = card;
        if (title != null && !title.isEmpty()) section(title);
        return card;
    }
    private void endCard() { activeContainer = root; }

    private LinearLayout listBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL); box.setPadding(8, 8, 8, 8);
        box.setBackgroundColor(0xFFFFFFFF); return box;
    }
    private TextView label(String text) {
        TextView t = new TextView(this); t.setText(text); t.setTextSize(13);
        t.setTextColor(0xFF344054); return t;
    }
    private void add(View v, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(bottom); (activeContainer == null ? root : activeContainer).addView(v, p);
    }
    private int dp(int value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
    private void section(String text) {
        TextView t = new TextView(this); t.setText(text); t.setTextSize(15);
        t.setTypeface(null, Typeface.BOLD); t.setTextColor(0xFF1D3557);
        t.setPadding(0, dp(7), 0, dp(4)); add(t, 3);
    }
    private EditText edit(String hint, boolean password) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setTextSize(14);
        e.setHint(hint); e.setPadding(dp(12), dp(8), dp(12), dp(8)); e.setBackgroundColor(0xFFFFFFFF);
        if (password) e.setInputType(0x00000081);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(48));
        p.bottomMargin = dp(7); (activeContainer == null ? root : activeContainer).addView(e, p); return e;
    }
    private EditText multiline(String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setTextSize(13);
        e.setGravity(Gravity.TOP | Gravity.START); e.setMinLines(3); e.setMaxLines(12);
        e.setInputType( android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setPadding(dp(10), dp(8), dp(10), dp(8)); e.setBackgroundColor(0xFFFFFFFF); return e;
    }
    private Spinner sortSpinner(String[] options) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        return spinner;
    }

    private ArrayList<String> sortPaths(List<String> input, int mode) {
        ArrayList<String> out = new ArrayList<>(input);
        Comparator<String> cmp;
        switch (mode) {
            case 1: cmp = String.CASE_INSENSITIVE_ORDER.reversed(); break;
            case 2: cmp = Comparator.comparing(x -> x.contains(".") ? x.substring(x.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : ""); break;
            case 3: cmp = Comparator.comparingInt(String::length); break;
            case 4: cmp = Comparator.comparingInt(String::length).reversed(); break;
            default: cmp = String.CASE_INSENSITIVE_ORDER; break;
        }
        Collections.sort(out, cmp);
        return out;
    }

    private Button button(String text) {
        Button b = new Button(this); b.setText(text); b.setAllCaps(false); b.setTextSize(14);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(12);
        b.setMinHeight(dp(36)); b.setMinimumHeight(dp(36)); b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(6), dp(2), dp(6), dp(2));
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF2457A6)); return b;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_FOLDER && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) {}
            selectedFolder = DocumentFile.fromTreeUri(this, uri);
            if (selectedFolder != null) { folderLabel.setText("Folder: " + selectedFolder.getName()); scanFolder(); }
        }
    }
    private void scanFolder() {
        entries.clear(); selectedPaths.clear(); rowChecks.clear(); fileList.removeAllViews();
        if (selectedFolder != null) walk(selectedFolder, "");
        for (FileEntry entry : entries) {
            CheckBox cb = new CheckBox(this);
            cb.setText(entry.path + "   (" + readableSize(entry.file.length()) + ")");
            cb.setTextSize(13); cb.setTextColor(0xFF202938);
            cb.setOnCheckedChangeListener((button, checked) -> {
                if (checked) selectedPaths.add(entry.path); else selectedPaths.remove(entry.path);
            });
            rowChecks.put(entry.path, cb); fileList.addView(cb);
        }
        selectAll.setChecked(false); status(entries.size() + " local file(s) found.");
    }
    private void walk(DocumentFile directory, String prefix) {
        DocumentFile[] children = directory.listFiles();
        Arrays.sort(children, (a, b) -> {
            if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
            return String.valueOf(a.getName()).compareToIgnoreCase(String.valueOf(b.getName()));
        });
        for (DocumentFile child : children) {
            String name = child.getName() == null ? "unnamed" : child.getName();
            String path = prefix.isEmpty() ? name : prefix + "/" + name;
            if (child.isDirectory()) walk(child, path); else if (child.isFile()) entries.add(new FileEntry(child, path));
        }
    }
    private String readableSize(long n) {
        if (n < 1024) return n + " B";
        if (n < 1024 * 1024) return String.format(Locale.US, "%.1f KB", n / 1024.0);
        return String.format(Locale.US, "%.1f MB", n / (1024.0 * 1024.0));
    }
    private String safeMessage(Exception e) {
        String m = e.getMessage(); if (m == null) return e.getClass().getSimpleName();
        return m.replaceAll("(?i)(token|authorization)[=: ]+[^ ,]+", "$1=[hidden]");
    }
    private String currentToken() {
        String t = tokenInput.getText().toString().trim();
        if (!t.isEmpty()) return t;
        return decryptToken();
    }
    private String[] repoParts() {
        String repo = repoInput.getText().toString().trim();
        String[] p = repo.split("/");
        if (p.length != 2 || p[0].isEmpty() || p[1].isEmpty()) throw new IllegalArgumentException("Repository must be owner/repository.");
        return p;
    }
    private String currentBranch() {
        String b = branchInput.getText().toString().trim();
        if (b.isEmpty()) throw new IllegalArgumentException("Enter a branch name.");
        return b;
    }
    private GitHubApi api() {
        String token = currentToken();
        if (token == null || token.trim().isEmpty()) throw new IllegalArgumentException("Enter and save a GitHub token.");
        String[] p = repoParts();
        return new GitHubApi(token.trim(), p[0], p[1], currentBranch());
    }
    private void startUpload() {
        if (selectedPaths.isEmpty()) { status("Choose a folder and select at least one local file."); return; }
        final ArrayList<FileEntry> chosen = new ArrayList<>();
        for (FileEntry e : entries) if (selectedPaths.contains(e.path)) chosen.add(e);
        final String message = messageInput.getText().toString().trim();
        if (message.isEmpty()) { status("Enter a commit message."); return; }
        final GitHubApi client;
        try { client = api(); if (tokenInput.getText().length() > 0) encryptToken(currentToken()); }
        catch (Exception e) { status(safeMessage(e)); return; }
        status("Uploading " + chosen.size() + " file(s)...");
        worker.execute(() -> {
            try {
                String result = client.upload(chosen, message);
                runOnUiThread(() -> { status(result); loadRemoteFiles(); });
            } catch (Exception e) { runOnUiThread(() -> status("Upload failed: " + safeMessage(e))); }
        });
    }

    private void loadRepositories() {
             final String token = currentToken();
        if (token == null || token.trim().isEmpty()) { status("Enter and save a GitHub token first."); return; }
        status("Loading repositories owned by your GitHub account...");
        worker.execute(() -> {
            try {
                GitHubApi client = new GitHubApi(token.trim(), "", "", "main");
                ArrayList<RepositoryEntry> loaded = client.listOwnedRepositories();
                runOnUiThread(() -> {
                    repositories.clear(); repositories.addAll(loaded);
                    selectedRepositories.clear(); repositoryChecks.clear();
                    showRepositories();
                    selectAllRepositories.setChecked(false);
                    status("Loaded " + loaded.size() + " owned repository/repositories. For deletion, token needs Administration: write.");
                });
            } catch (Exception e) { runOnUiThread(() -> status("Repository list failed: " + safeMessage(e))); }
        });
    }

    private void showRepositories() {
        repositoryList.removeAllViews();
        if (repositories.isEmpty()) {
            TextView empty = label("No owned repositories loaded. Tap Load / Refresh.");
            repositoryList.addView(empty); return;
        }
        String filter = repositorySearchInput == null ? "" : repositorySearchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        ArrayList<RepositoryEntry> display = new ArrayList<>(repositories);
        int sortMode = repositorySortSpinner == null ? 0 : repositorySortSpinner.getSelectedItemPosition();
        Comparator<RepositoryEntry> repoCmp;
        switch (sortMode) {
            case 1: repoCmp = (a,b) -> b.fullName.compareToIgnoreCase(a.fullName); break;
            case 2: repoCmp = (a,b) -> a.visibility.equals(b.visibility) ? a.fullName.compareToIgnoreCase(b.fullName) : (a.visibility.equals("Public") ? -1 : 1); break;
            case 3: repoCmp = (a,b) -> a.visibility.equals(b.visibility) ? a.fullName.compareToIgnoreCase(b.fullName) : (a.visibility.equals("Private") ? -1 : 1); break;
            case 4: repoCmp = Comparator.comparing(a -> a.defaultBranch.toLowerCase(Locale.ROOT)); break;
            case 5: repoCmp = (a,b) -> b.defaultBranch.compareToIgnoreCase(a.defaultBranch); break;
            default: repoCmp = Comparator.comparing(a -> a.fullName.toLowerCase(Locale.ROOT)); break;
        }
        Collections.sort(display, repoCmp);
        for (RepositoryEntry repo : display) {
            if (!filter.isEmpty() && !repo.fullName.toLowerCase(Locale.ROOT).contains(filter)) continue;
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            CheckBox cb = new CheckBox(this);
            cb.setText(repo.fullName + "  •  " + repo.visibility + "  •  default: " +
                    (repo.defaultBranch.isEmpty() ? "(none)" : repo.defaultBranch));
            cb.setTextSize(12); cb.setTextColor(0xFF202938);
            cb.setChecked(selectedRepositories.contains(repo.fullName));
            cb.setOnCheckedChangeListener((button, checked) -> {
                if (checked) selectedRepositories.add(repo.fullName); else selectedRepositories.remove(repo.fullName);
            });
            repositoryChecks.put(repo.fullName, cb);
            row.addView(cb, new LinearLayout.LayoutParams(0, -2, 1));
            Button deleteOne = button("Delete");
            deleteOne.setTextSize(11);
            deleteOne.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFB42318));
            deleteOne.setOnClickListener(v -> confirmSingleRepositoryDeletion(repo.fullName));
            row.addView(deleteOne, new LinearLayout.LayoutParams(-2, -2));
            repositoryList.addView(row);
        }
    }

    private void filterRepositories() {
        selectedRepositories.clear();
        if (selectAllRepositories != null) selectAllRepositories.setChecked(false);
        showRepositories();
        status("Repository search applied. Previous selections were cleared for safety.");
    }

    private void confirmSingleRepositoryDeletion(String fullName) {
        confirmRepositoryTargets(new ArrayList<>(Collections.singletonList(fullName)), "DELETE 1");
    }

    private void confirmRepositoryDeletion(boolean all) {
        ArrayList<String> targets = new ArrayList<>();
        if (all) {
            for (RepositoryEntry r : repositories) targets.add(r.fullName);
        } else {
            for (RepositoryEntry r : repositories) if (selectedRepositories.contains(r.fullName)) targets.add(r.fullName);
        }
        if (targets.isEmpty()) { status(all ? "No repositories are loaded." : "Select at least one repository."); return; }
        // Use the same count-based confirmation for single, selected and all-listed deletion.
        String required = "DELETE " + targets.size();
        confirmRepositoryTargets(targets, required);
    }

    private void confirmRepositoryTargets(ArrayList<String> targets, String required) {
        StringBuilder fullText = new StringBuilder(required);
        for (String name : targets) fullText.append("\n").append(name);
        String confirmationText = fullText.toString();
        StringBuilder names = new StringBuilder();
        for (String name : targets) names.append("• ").append(name).append("\n");
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        TextView warning = label("This permanently deletes the selected GitHub repositories, including their issues, settings and repository history. This cannot be undone from ATG.\n\n" + names);
        box.addView(warning);
        EditText confirmation = new EditText(this);
        confirmation.setSingleLine(false); confirmation.setMinLines(4); confirmation.setMaxLines(10);
        confirmation.setTextSize(13);
        confirmation.setHint("Complete confirmation text is filled automatically");
        confirmation.setTextColor(0xFF202124);
        confirmation.setHintTextColor(0xFF777777);
        confirmation.setGravity(Gravity.TOP | Gravity.START);
        confirmation.setPadding(dp(12), dp(8), dp(12), dp(8));
        confirmation.setBackgroundColor(0xFFFFFFFF);
        confirmation.setVerticalScrollBarEnabled(true);
        confirmation.setMovementMethod(new android.text.method.ScrollingMovementMethod());
        LinearLayout.LayoutParams confirmParams = new LinearLayout.LayoutParams(-1, dp(130));
        confirmParams.topMargin = dp(10); box.addView(confirmation, confirmParams);
        Button copyText = button("Copy Full Confirmation Text");
        copyText.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("ATG repository deletion confirmation", confirmationText));
            status("Complete confirmation text copied.");
        });
        box.addView(copyText);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("PERMANENT repository deletion")
                .setView(box).setNegativeButton("Cancel", (d,w) -> {})
                .setPositiveButton("Delete permanently", null).create();
        dialog.setOnShowListener(ignored -> {
            confirmation.setText(confirmationText);
            confirmation.setSelection(0);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                if (!confirmationText.equals(confirmation.getText().toString().trim())) {
                    confirmation.setError("The complete text must match. Nothing was deleted."); return;
                }
                dialog.dismiss(); deleteRepositories(new ArrayList<>(targets));
            });
        });
        dialog.show();
    }

    private void copyRepositoryNames(boolean selectedOnly) {
        StringBuilder text = new StringBuilder();
        for (RepositoryEntry repo : repositories) {
            if (!selectedOnly || selectedRepositories.contains(repo.fullName)) {
                if (text.length() > 0) text.append("\n");
                text.append(repo.fullName);
            }
        }
        if (text.length() == 0) { status(selectedOnly ? "No repositories are selected." : "No repository list is loaded."); return; }
        android.content.ClipboardManager cm = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("ATG repository names", text.toString()));
        status((selectedOnly ? "Selected repository names" : "Repository list") + " copied.");
    }

    private void enterAllViewMode() {
        if (allViewMode || editorInput == null) return;
        editorOriginalParent = (View) editorInput.getParent();
        if (editorOriginalParent instanceof android.view.ViewGroup) {
            android.view.ViewGroup parent = (android.view.ViewGroup) editorOriginalParent;
            editorOriginalIndex = parent.indexOfChild(editorInput);
            ViewGroup.LayoutParams params = editorInput.getLayoutParams();
            editorOriginalParams = params instanceof LinearLayout.LayoutParams ? new LinearLayout.LayoutParams((LinearLayout.LayoutParams) params) : new LinearLayout.LayoutParams(-1, -2);
            parent.removeView(editorInput);
        }
        editorInput.setTextSize(14);
        editorInput.setPadding(dp(12), dp(12), dp(12), dp(12));
        editorInput.setBackgroundColor(0xFFFFFFFF);
        editorInput.setGravity(Gravity.TOP | Gravity.START);
        editorInput.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));
        setContentView(editorInput);
        allViewMode = true;
        editorInput.requestFocus();
        status("All View: press the device Back button to return to the main screen.");
    }

    private void exitAllViewMode() {
        if (!allViewMode) return;
        if (editorInput.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) editorInput.getParent()).removeView(editorInput);
        }
        setContentView(mainScroll);
        if (editorOriginalParent instanceof android.view.ViewGroup) {
            android.view.ViewGroup parent = (android.view.ViewGroup) editorOriginalParent;
            int index = Math.max(0, Math.min(editorOriginalIndex, parent.getChildCount()));
            parent.addView(editorInput, index, editorOriginalParams);
        }
        allViewMode = false;
    }

    @Override public void onBackPressed() {
        if (allViewMode) { exitAllViewMode(); return; }
        super.onBackPressed();
    }

    private void deleteRepositories(ArrayList<String> targets) {
        final String token = currentToken();
        if (token == null || token.trim().isEmpty()) { status("Enter and save a GitHub token first."); return; }
        status("Deleting " + targets.size() + " repository/repositories. Do not close ATG...");
        worker.execute(() -> {
            int deleted = 0; ArrayList<String> failed = new ArrayList<>();
            GitHubApi client = new GitHubApi(token.trim(), "", "", "main");
            for (String fullName : targets) {
                try { client.deleteRepository(fullName); deleted++; }
                catch (Exception e) { failed.add(fullName + " (" + safeMessage(e) + ")"); }
            }
            final int successCount = deleted;
            final ArrayList<String> failures = failed;
            runOnUiThread(() -> {
                status("Deletion finished: " + successCount + " deleted, " + failures.size() + " failed." +
                        (failures.isEmpty() ? "" : " Check permissions and status: " + failures));
                loadRepositories();
            });
        });
    }

    private void loadRemoteFiles() {
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        status("Loading repository file list...");
        worker.execute(() -> {
            try {
                ArrayList<String> paths = client.listFiles();
                runOnUiThread(() -> {
                    remotePaths.clear(); remotePaths.addAll(paths);
                    showRemotePaths(paths);
                    remoteFileLabel.setText(paths.size() + " file(s) in repository.");
                    status("Repository file list loaded.");
                });
            } catch (Exception e) { runOnUiThread(() -> status("Load failed: " + safeMessage(e))); }
        });
    }
    private void showRemotePaths(List<String> paths) {
        remoteList.removeAllViews();
        for (String path : paths) {
            TextView row = new TextView(this); row.setText(path); row.setTextSize(13);
            row.setTextColor(0xFF202938); row.setPadding(dp(6), dp(8), dp(6), dp(8));
            row.setOnClickListener(v -> { remotePathInput.setText(path); openRemoteFile(); });
            remoteList.addView(row);
        }
    }
    private void searchRepository() {
        String query = searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) { status("Enter a search term."); return; }
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        status("Searching file names and text files...");
        worker.execute(() -> {
            try {
                ArrayList<String> found = client.searchFiles(remotePaths, query);
                runOnUiThread(() -> {
                    lastSearchResults = new ArrayList<>(found);
                    showRemotePaths(sortPaths(found, resultSortSpinner == null ? 0 : resultSortSpinner.getSelectedItemPosition()));
                    remoteFileLabel.setText(found.size() + " matching file(s). Tap a result to open. Sort: " +
                            (resultSortSpinner == null ? "Path A-Z" : resultSortSpinner.getSelectedItem().toString()));
                    status("Search completed.");
                });
            } catch (Exception e) { runOnUiThread(() -> status("Search failed: " + safeMessage(e))); }
        });
    }
    private void openRemoteFile() {
        String path = remotePathInput.getText().toString().trim();
        if (path.isEmpty()) { status("Enter or select a remote file path."); return; }
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        status("Downloading " + path + "...");
        worker.execute(() -> {
            try {
                JSONObject file = client.getFile(path);
                String content = new String(android.util.Base64.decode(file.getString("content").replaceAll("\\s", ""),
                        android.util.Base64.DEFAULT), StandardCharsets.UTF_8);
                String sha = file.getString("sha");
                runOnUiThread(() -> {
                    openedRemotePath = path; openedRemoteSha = sha;
                    editorInput.setText(content);
                    status("Opened " + path + ". Edit and save when ready.");
                });
            } catch (Exception e) { runOnUiThread(() -> status("Open failed: " + safeMessage(e))); }
        });
    }
    private void pasteClipboard() {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) { status("Clipboard is empty."); return; }
            ClipData.Item item = cm.getPrimaryClip().getItemAt(0);
            CharSequence text = item.coerceToText(this);
            if (text == null) { status("Clipboard has no text."); return; }
            int start = Math.max(editorInput.getSelectionStart(), 0);
            int end = Math.max(editorInput.getSelectionEnd(), 0);
            editorInput.getText().replace(Math.min(start,end), Math.max(start,end), text);
            status("Clipboard text pasted into editor.");
        } catch (Exception e) { status("Paste failed: " + safeMessage(e)); }
    }
    private void copyEditor() {
        android.content.ClipboardManager cm = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("ATG code", editorInput.getText().toString()));
            status("Editor content copied.");
        }
    }
    private void replaceText() {
        String oldText = findInput.getText().toString();
        if (oldText.isEmpty()) { status("Enter the text to find."); return; }
        String original = editorInput.getText().toString();
        int count = countOccurrences(original, oldText);
        if (count == 0) { status("The exact text was not found."); return; }
        editorInput.setText(original.replace(oldText, replaceInput.getText().toString()));
        status(count + " occurrence(s) replaced in editor. Save to apply to GitHub.");
    }
    private int countOccurrences(String text, String target) {
        int count = 0, at = 0;
        while ((at = text.indexOf(target, at)) >= 0) { count++; at += target.length(); }
        return count;
    }
    private void insertCode() {
        String anchor = anchorInput.getText().toString();
        String snippet = snippetInput.getText().toString();
        if (anchor.isEmpty() || snippet.isEmpty()) { status("Enter both an exact anchor and a code snippet."); return; }
        String content = editorInput.getText().toString();
        int at = content.indexOf(anchor);
        if (at < 0) { status("Anchor not found. No code was inserted."); return; }
        if (content.indexOf(anchor, at + anchor.length()) >= 0) {
            status("Anchor occurs more than once. Make it more specific to avoid inserting in the wrong place."); return;
        }
        int insertAt = at + anchor.length();
        String separator = (insertAt < content.length() && content.charAt(insertAt) != '\n') ? "\n" : "";
        editorInput.setText(content.substring(0, insertAt) + separator + snippet
                + (snippet.endsWith("\n") ? "" : "\n") + content.substring(insertAt));
        status("Code inserted after the unique anchor in the editor. Review before saving.");
    }
    private void saveRemoteFile() {
        String path = remotePathInput.getText().toString().trim();
        if (path.isEmpty()) path = openedRemotePath;
        if (path.isEmpty()) { status("Enter a remote file path."); return; }
        final String target = path;
        final String content = editorInput.getText().toString();
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        String msg = messageInput.getText().toString().trim();
        if (msg.isEmpty()) msg = "Update " + target + " with ATG";
        final String commitMessage = msg;
        status("Saving " + target + "...");
        worker.execute(() -> {
            try {
                JSONObject existing = null;
                try { existing = client.getFile(target); } catch (IOException notFound) {
                    if (!notFound.getMessage().contains("404")) throw notFound;
                }
                String sha = existing == null ? null : existing.optString("sha", null);
                String result = client.putFile(target, content, sha, commitMessage);
                JSONObject updated = client.getFile(target);
                String newSha = updated.optString("sha", "");
                runOnUiThread(() -> {
                    openedRemotePath = target; openedRemoteSha = newSha;
                    status(result + " Review the saved file on GitHub.");
                    loadRemoteFiles();
                });
            } catch (Exception e) { runOnUiThread(() -> status("Save failed: " + safeMessage(e))); }
        });
    }
    private void confirmDeleteRemote() {
        String path = remotePathInput.getText().toString().trim();
        if (path.isEmpty()) path = openedRemotePath;
        if (path.isEmpty()) { status("Enter or select a remote file path first."); return; }
        final String target = path;
        new AlertDialog.Builder(this).setTitle("Delete remote file?")
                .setMessage("This will create a commit deleting:\n\n" + target + "\n\nThis action changes the GitHub repository. Continue?")
                .setNegativeButton("Cancel", (d,w) -> {})
                .setPositiveButton("Delete", (d,w) -> deleteRemote(target)).show();
    }
    private void deleteRemote(String path) {
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        String msg = messageInput.getText().toString().trim();
        if (msg.isEmpty()) msg = "Delete " + path + " with ATG";
        final String commitMessage = msg;
        status("Deleting " + path + "...");
        worker.execute(() -> {
            try {
                JSONObject file = client.getFile(path);
                String result = client.deleteFile(path, file.getString("sha"), commitMessage);
                runOnUiThread(() -> {
                    if (path.equals(openedRemotePath)) { openedRemotePath = ""; openedRemoteSha = ""; editorInput.setText(""); }
                    status(result); loadRemoteFiles();
                });
            } catch (Exception e) { runOnUiThread(() -> status("Delete failed: " + safeMessage(e))); }
        });
    }

    private void updateLineNumbers(CharSequence text) {
        if (lineNumbers == null) return;
        int count = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') count++;
        StringBuilder numbers = new StringBuilder();
        for (int i = 1; i <= count; i++) { if (i > 1) numbers.append('\n'); numbers.append(i); }
        lineNumbers.setText(numbers.toString());
    }
    private void status(String text) {
        if (statusLabel != null) statusLabel.setText(text);
        if (infoLabel != null) infoLabel.setText("نتیجه عملیات: " + text + "\nOperation result: " + text);
        if (activityLamp != null) {
            String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
            int color = (lower.contains("loading") || lower.contains("uploading") || lower.contains("saving") || lower.contains("creating") || lower.contains("deleting") || lower.contains("working")) ? 0xFF258BFF : ((lower.contains("failed") || lower.contains("error") || text.contains("ناموفق")) ? 0xFFE54848 : 0xFF20A66A);
            activityLamp.setTextColor(color);
            activityLamp.setText("●");
            uiHandler.removeCallbacksAndMessages(activityLamp);
            if (!(lower.contains("loading") || lower.contains("uploading") || lower.contains("saving") || lower.contains("creating") || lower.contains("deleting") || lower.contains("working"))) {
                Runnable reset = () -> activityLamp.setTextColor(0xFF98A2B3);
                uiHandler.postDelayed(reset, 2000);
            }
        }
    }
    private void showHelp() {
        new AlertDialog.Builder(this).setTitle("راهنمای برنامه | ATG Help")
            .setMessage("فارسی:\n۱. توکن GitHub را وارد و ذخیره کنید.\n۲. مخزن و شاخه را مشخص کنید.\n۳. برای مشاهده فایل‌ها Load را بزنید.\n۴. فایل‌ها را ویرایش یا ایجاد کنید و با Commit ثبت کنید.\n۵. عملیات حساس حذف را با دقت تأیید کنید.\n\nEnglish:\n1. Enter and securely save your GitHub token.\n2. Set repository and branch.\n3. Tap Load to view repository files.\n4. Edit or create files and commit changes.\n5. Confirm destructive actions carefully.")
            .setPositiveButton("OK", null).show();
    }
    private void runMgitAction(String action) {
        switch (action) {
            case "Config":
                new AlertDialog.Builder(this).setTitle("Config").setMessage("Configure the repository, branch, token and commit message in the fields below.\nتنظیمات مخزن، شاخه، توکن و پیام Commit در کادرهای اصلی انجام می‌شود.").setPositiveButton("OK", null).show(); break;
            case "Add Remote": case "Delete Remote": manageRemoteTarget(action.equals("Add Remote")); break;
            case "Pull": loadRemoteFiles(); break;
            case "Push": startUpload(); break;
            case "Commit": saveRemoteFile(); break;
            case "All To Stage":
                if (selectAll != null) selectAll.setChecked(true);
                status("All local project files selected for the next upload/commit.\nهمه فایل‌های محلی برای ارسال و ثبت انتخاب شدند."); break;
        }
    }
    private void manageRemoteTarget(boolean addTarget) {
        EditText target = new EditText(this); target.setSingleLine(true); target.setHint("owner/repository");
        new AlertDialog.Builder(this).setTitle(addTarget ? "Add Remote" : "Delete Remote")
            .setView(target).setNegativeButton("Cancel", null).setPositiveButton(addTarget ? "Add" : "Delete", (d,w) -> {
                String value = target.getText().toString().trim();
                if (!value.matches("[^/\s]+/[^/\s]+")) { status("Enter a valid owner/repository."); return; }
                android.content.SharedPreferences sp = getSharedPreferences("atg_remotes", MODE_PRIVATE);
                java.util.Set<String> saved = new java.util.HashSet<>(sp.getStringSet("targets", new java.util.HashSet<>()));
                if (addTarget) saved.add(value); else saved.remove(value);
                sp.edit().putStringSet("targets", saved).apply();
                status((addTarget ? "Remote target added: " : "Remote target removed: ") + value);
            }).show();
    }
    private void createRepositoryItem(boolean folder) {
        EditText name = new EditText(this); name.setSingleLine(true);
        name.setHint(folder ? "folder-name" : "path/file.txt");
        new AlertDialog.Builder(this).setTitle(folder ? "Create New Folder" : "Create New File").setView(name)
            .setNegativeButton("Cancel", null).setPositiveButton("Create", (d,w) -> {
                String path = name.getText().toString().trim();
                if (path.isEmpty() || path.startsWith("/") || path.contains("..")) { status("Enter a valid relative path."); return; }
                if (folder) path = path.replaceAll("/+$", "") + "/.gitkeep";
                final String finalPath = path; final GitHubApi client;
                try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
                final String content = folder ? "" : "";
                status("Creating " + finalPath + "...");
                worker.execute(() -> { try {
                    String result = client.putFile(finalPath, content, "", "Create " + finalPath);
                    final String done = result; runOnUiThread(() -> { status(done); loadRemoteFiles(); });
                } catch (Exception e) { runOnUiThread(() -> status("Create failed: " + safeMessage(e))); } });
            }).show();
    }
    private void encryptToken(String token) throws Exception {
        SecretKey key = getOrCreateKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] encrypted = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
        String value = android.util.Base64.encodeToString(cipher.getIV(), android.util.Base64.NO_WRAP)
                + ":" + android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP);
        getSharedPreferences("atg_secure", MODE_PRIVATE).edit().putString("token", value).apply();
    }
    private String decryptToken() {
        try {
            String stored = getSharedPreferences("atg_secure", MODE_PRIVATE).getString("token", null);
            if (stored == null) return null;
            String[] parts = stored.split(":");
            SecretKey key = getOrCreateKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128,
                    android.util.Base64.decode(parts[0], android.util.Base64.NO_WRAP)));
            return new String(cipher.doFinal(android.util.Base64.decode(parts[1],
                    android.util.Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) { return null; }
    }
    private SecretKey getOrCreateKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) return (SecretKey) ks.getKey(KEY_ALIAS, null);
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new android.security.keystore.KeyGenParameterSpec.Builder(
                KEY_ALIAS, android.security.keystore.KeyProperties.PURPOSE_ENCRYPT
                | android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }

    private class GitHubApi {
        private final String token, owner, repository, branch;
        private final String api = "https://api.github.com";
        GitHubApi(String t, String o, String r, String b) { token=t; owner=o; repository=r; branch=b; }

        ArrayList<RepositoryEntry> listOwnedRepositories() throws Exception {
            ArrayList<RepositoryEntry> result = new ArrayList<>();
            for (int page = 1; page <= 100; page++) {
                JSONArray items = requestArray("GET", "/user/repos?visibility=all&affiliation=owner&sort=full_name&direction=asc&per_page=100&page=" + page);
                if (items.length() == 0) break;
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.getJSONObject(i);
                    String full = item.optString("full_name", "");
                    if (full.isEmpty()) continue;
                    String visibility = item.optBoolean("private", false) ? "Private" : "Public";
                    result.add(new RepositoryEntry(full, visibility, item.optString("default_branch", "")));
                }
                if (items.length() < 100) break;
            }
            return result;
        }

        void deleteRepository(String fullName) throws Exception {
            String[] parts = fullName.split("/", 2);
            if (parts.length != 2) throw new IOException("Invalid repository name: " + fullName);
            request("DELETE", "/repos/" + enc(parts[0]) + "/" + enc(parts[1]), null);
        }

        JSONArray requestArray(String method, String path) throws Exception {
            String response = requestRaw(method, path, null);
            return new JSONArray(response);
        }

        String upload(ArrayList<FileEntry> chosen, String message) throws Exception {
            JSONObject ref = request("GET", "/repos/" + owner + "/" + repository + "/git/ref/heads/" + enc(branch), null);
            String baseCommit = ref.getJSONObject("object").getString("sha");
            JSONObject commit = request("GET", "/repos/" + owner + "/" + repository + "/git/commits/" + baseCommit, null);
            String baseTree = commit.getJSONObject("tree").getString("sha");
            JSONArray treeEntries = new JSONArray();
            for (FileEntry entry : chosen) {
                byte[] bytes;
                try (InputStream in = getContentResolver().openInputStream(entry.file.getUri());
                     ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    if (in == null) throw new IOException("Cannot read " + entry.path);
                    byte[] buffer = new byte[8192]; int count;
                    while ((count=in.read(buffer))!=-1) out.write(buffer,0,count);
                    bytes=out.toByteArray();
                }
                JSONObject blobBody = new JSONObject();
                blobBody.put("content", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP));
                blobBody.put("encoding", "base64");
                JSONObject blob = request("POST", "/repos/" + owner + "/" + repository + "/git/blobs", blobBody);
                JSONObject item = new JSONObject(); item.put("path", entry.path);
                item.put("mode", "100644"); item.put("type", "blob"); item.put("sha", blob.getString("sha"));
                treeEntries.put(item);
            }
            JSONObject treeBody = new JSONObject(); treeBody.put("base_tree", baseTree); treeBody.put("tree", treeEntries);
            JSONObject tree = request("POST", "/repos/" + owner + "/" + repository + "/git/trees", treeBody);
            JSONObject commitBody = new JSONObject(); commitBody.put("message", message);
            commitBody.put("tree", tree.getString("sha"));
            JSONArray parents = new JSONArray(); parents.put(baseCommit); commitBody.put("parents", parents);
            JSONObject newCommit = request("POST", "/repos/" + owner + "/" + repository + "/git/commits", commitBody);
            JSONObject update = new JSONObject(); update.put("sha", newCommit.getString("sha")); update.put("force", false);
            request("PATCH", "/repos/" + owner + "/" + repository + "/git/refs/heads/" + enc(branch), update);
            return "Success! " + chosen.size() + " file(s) committed. Commit " + newCommit.getString("sha").substring(0,7);
        }
        ArrayList<String> listFiles() throws Exception {
            JSONObject ref = request("GET", "/repos/" + owner + "/" + repository + "/git/ref/heads/" + enc(branch), null);
            String commitSha = ref.getJSONObject("object").getString("sha");
            JSONObject commit = request("GET", "/repos/" + owner + "/" + repository + "/git/commits/" + commitSha, null);
            String treeSha = commit.getJSONObject("tree").getString("sha");
            JSONObject tree = request("GET", "/repos/" + owner + "/" + repository + "/git/trees/" + treeSha + "?recursive=1", null);
            if (tree.optBoolean("truncated", false)) throw new IOException("Repository tree is too large; GitHub returned a truncated file list.");
            JSONArray items = tree.getJSONArray("tree");
            ArrayList<String> result = new ArrayList<>();
            for (int i=0;i<items.length();i++) {
                JSONObject item=items.getJSONObject(i);
                if ("blob".equals(item.optString("type"))) result.add(item.getString("path"));
            }
            Collections.sort(result, String.CASE_INSENSITIVE_ORDER); return result;
        }
        ArrayList<String> searchFiles(List<String> paths, String query) throws Exception {
            List<String> source = paths.isEmpty() ? listFiles() : new ArrayList<>(paths);
            ArrayList<String> found = new ArrayList<>();
            int inspected = 0;
            for (String p : source) {
                if (p.toLowerCase(Locale.ROOT).contains(query)) { found.add(p); continue; }
                if (inspected >= 100) continue;
                String lower=p.toLowerCase(Locale.ROOT);
                if (!(lower.endsWith(".java") || lower.endsWith(".kt") || lower.endsWith(".xml")
                        || lower.endsWith(".gradle") || lower.endsWith(".kts") || lower.endsWith(".txt")
                        || lower.endsWith(".md") || lower.endsWith(".yml") || lower.endsWith(".yaml")
                        || lower.endsWith(".properties") || lower.endsWith(".json"))) continue;
                inspected++;
                try {
                    JSONObject f=getFile(p);
                    String text=new String(android.util.Base64.decode(f.getString("content").replaceAll("\\s",""),
                            android.util.Base64.DEFAULT), StandardCharsets.UTF_8);
                    if (text.toLowerCase(Locale.ROOT).contains(query)) found.add(p);
                } catch (Exception ignored) {}
            }
            return found;
        }
        JSONObject getFile(String path) throws Exception {
            return request("GET", "/repos/" + owner + "/" + repository + "/contents/" + encPath(path)
                    + "?ref=" + enc(branch), null);
        }
        String putFile(String path, String content, String sha, String message) throws Exception {
            JSONObject body=new JSONObject(); body.put("message",message);
            body.put("content",android.util.Base64.encodeToString(content.getBytes(StandardCharsets.UTF_8),android.util.Base64.NO_WRAP));
            body.put("branch",branch); if (sha!=null && !sha.isEmpty()) body.put("sha",sha);
            JSONObject result=request("PUT","/repos/"+owner+"/"+repository+"/contents/"+encPath(path),body);
            return "Saved and committed " + path + ". Commit " + result.getJSONObject("commit").getString("sha").substring(0,7);
        }
        String deleteFile(String path, String sha, String message) throws Exception {
            JSONObject body=new JSONObject(); body.put("message",message); body.put("sha",sha); body.put("branch",branch);
            JSONObject result=request("DELETE","/repos/"+owner+"/"+repository+"/contents/"+encPath(path),body);
            return "Deleted " + path + ". Commit " + result.getJSONObject("commit").getString("sha").substring(0,7);
        }
        JSONObject request(String method, String path, JSONObject body) throws Exception {
            String response = requestRaw(method, path, body);
            if (response.trim().isEmpty()) return new JSONObject();
            return new JSONObject(response);
        }
        String requestRaw(String method, String path, JSONObject body) throws Exception {
            HttpURLConnection c=(HttpURLConnection)new URL(api+path).openConnection();
            c.setRequestMethod(method); c.setConnectTimeout(20000); c.setReadTimeout(60000);
            c.setRequestProperty("Accept","application/vnd.github+json");
            c.setRequestProperty("Authorization","Bearer "+token);
            c.setRequestProperty("X-GitHub-Api-Version","2022-11-28");
            c.setRequestProperty("User-Agent","ATG-Android");
            if(body!=null) {
                c.setDoOutput(true); c.setRequestProperty("Content-Type","application/json; charset=utf-8");
                try(OutputStream out=c.getOutputStream()) { out.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            }
            int code=c.getResponseCode();
            InputStream stream=(code>=200 && code<300)?c.getInputStream():c.getErrorStream();
            String response;
            try(InputStream in=stream; ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                if(in!=null) { byte[] buf=new byte[8192]; int n; while((n=in.read(buf))!=-1) out.write(buf,0,n); }
                response=out.toString("UTF-8");
            } finally { c.disconnect(); }
            if(code<200 || code>=300) {
                String detail=response;
                try { detail=new JSONObject(response).optString("message",response); } catch(Exception ignored) {}
                throw new IOException("GitHub HTTP "+code+": "+detail);
            }
            return response;
        }
        String enc(String value) throws Exception { return java.net.URLEncoder.encode(value,"UTF-8").replace("+","%20"); }
        String encPath(String path) throws Exception {
            String[] parts=path.split("/");
            StringBuilder b=new StringBuilder();
            for(int i=0;i<parts.length;i++) { if(i>0)b.append('/'); b.append(enc(parts[i])); }
            return b.toString();
        }
    }

    @Override protected void onDestroy() { super.onDestroy(); worker.shutdown(); }
}
