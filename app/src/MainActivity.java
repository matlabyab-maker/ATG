package com.atg.explorer;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.Intent;
import android.content.ClipData;
import android.net.Uri;
import android.graphics.Typeface;
import android.view.View;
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
    private EditText tokenInput, repoInput, branchInput, messageInput;
    private EditText remotePathInput, searchInput, repositorySearchInput, editorInput, findInput, replaceInput, anchorInput, snippetInput;
    private TextView folderLabel, statusLabel, remoteFileLabel;
    private TextView autoWorkInfo, newProjectInfo, autoWorkLamp, newProjectLamp, lineNumberGutter;
    private EditText newProjectNameInput, newProjectDescriptionInput, newProjectPackageInput;
    private DocumentFile newProjectParentFolder;
    private static final int PICK_NEW_PROJECT_FOLDER = 73;
    private CheckBox newProjectPrivateInput;
    private static final int PICK_AAWP_PACKAGE = 72;
    private JSONObject loadedAawpPackage;
    private String loadedAawpName = "";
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
        boolean canAdmin;
        RepositoryEntry(String fullName, String visibility, String defaultBranch, boolean canAdmin) {
            this.fullName = fullName; this.visibility = visibility; this.defaultBranch = defaultBranch; this.canAdmin = canAdmin;
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        String saved = decryptToken();
        if (saved != null) tokenInput.setText(saved);
        restoreTargetConfig();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(16, 16, 16, 24);
        root.setBackgroundColor(0xFFF2F3F5);
        scroll.addView(root);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("ATG  |  Android to GitHub  |  v3.0");
        title.setTextSize(23); title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFF17243A); add(title, 8);
        TextView subtitle = new TextView(this);
        subtitle.setText("Repository Manager  •  Upload • Edit • Search • Delete");
        subtitle.setTextSize(13); subtitle.setTextColor(0xFF566273); add(subtitle, 6);

        // Auto Work: AAWP package intake, validation, preview and confirmed execution.
        LinearLayout autoCard = makeCard();
        root.addView(autoCard, cardParamsForCard());
        LinearLayout autoHeader = new LinearLayout(this);
        autoHeader.setOrientation(LinearLayout.HORIZONTAL);
        autoHeader.setGravity(Gravity.CENTER_VERTICAL);
        autoCard.addView(autoHeader);
        autoWorkLamp = addStatusLamp(autoHeader);
        TextView autoTitle = label("Auto Work");
        autoTitle.setTextSize(18); autoTitle.setTypeface(null, Typeface.BOLD);
        autoHeader.addView(autoTitle, new LinearLayout.LayoutParams(0, -2, 1));
        Button autoRunButton = compactButton("Auto Work");
        autoRunButton.setTextSize(13);
        autoRunButton.setMinHeight(dp(44)); autoRunButton.setMinimumHeight(dp(44));
        autoRunButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFD63384));
        autoHeader.addView(autoRunButton);
        autoWorkInfo = infoStrip("Ready. Load an AAWP JSON package to inspect changes. Nothing is applied before confirmation.");
        autoCard.addView(autoWorkInfo);
        LinearLayout autoActions = new LinearLayout(this);
        autoActions.setOrientation(LinearLayout.HORIZONTAL);
        autoCard.addView(autoActions);
        addCompact(autoActions, "Load", v -> chooseAawpPackage());
        addCompact(autoActions, "Preview", v -> previewAawp());
        addCompact(autoActions, "Create New File", v -> createRemoteFileDialog());
        addCompact(autoActions, "Create New Folder", v -> createRemoteFolderDialog());
        autoRunButton.setOnClickListener(v -> previewAawp());

        // New Project: create a GitHub repository and set ATG's API destination.
        LinearLayout newProjectCard = makeCard();
        root.addView(newProjectCard, cardParamsForCard());
        LinearLayout newHeader = new LinearLayout(this);
        newHeader.setOrientation(LinearLayout.HORIZONTAL);
        newHeader.setGravity(Gravity.CENTER_VERTICAL);
        newProjectCard.addView(newHeader);
        newProjectLamp = addStatusLamp(newHeader);
        TextView newTitle = label("New Project");
        newTitle.setTextSize(18); newTitle.setTypeface(null, Typeface.BOLD);
        newHeader.addView(newTitle, new LinearLayout.LayoutParams(0, -2, 1));
        newProjectInfo = infoStrip("Ready. Enter a project name and create a new GitHub repository or configure an existing destination.");
        newProjectCard.addView(newProjectInfo);
        newProjectNameInput = compactEdit("Repository name");
        newProjectCard.addView(newProjectNameInput);
        newProjectDescriptionInput = compactEdit("Description (optional)");
        newProjectCard.addView(newProjectDescriptionInput);
        newProjectPackageInput = compactEdit("Package name (e.g. com.example.myapp)");
        newProjectCard.addView(newProjectPackageInput);
        LinearLayout projectFolderRow = new LinearLayout(this);
        projectFolderRow.setOrientation(LinearLayout.HORIZONTAL);
        newProjectCard.addView(projectFolderRow);
        addCompact(projectFolderRow, "Choose Local Folder", v -> chooseNewProjectFolder());
        newProjectPrivateInput = new CheckBox(this);
        newProjectPrivateInput.setText("Private repository");
        newProjectPrivateInput.setTextSize(12);
        newProjectCard.addView(newProjectPrivateInput);
        LinearLayout projectActions = new LinearLayout(this);
        projectActions.setOrientation(LinearLayout.HORIZONTAL);
        newProjectCard.addView(projectActions);
        addCompact(projectActions, "Automatic Create", v -> createNewGitHubProject());
        addCompact(projectActions, "Manual Setup", v -> manualProjectSetup());
        addCompact(projectActions, "Config", v -> setProjectConfig());
        addCompact(projectActions, "Remote", v -> setProjectRemote());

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
        repositoryList = listBox(); add(repositoryList, 6);
        Button deleteSelectedRepositories = button("Delete Selected Repository / Repositories");
        deleteSelectedRepositories.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFB42318));
        deleteSelectedRepositories.setOnClickListener(v -> confirmRepositoryDeletion(false)); add(deleteSelectedRepositories, 6);
        Button deleteAllRepositories = button("Delete ALL My Listed Repositories");
        deleteAllRepositories.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF8A1C13));
        deleteAllRepositories.setOnClickListener(v -> confirmRepositoryDeletion(true)); add(deleteAllRepositories, 6);
        TextView repositoryNote = label("Token settings: Repository access must include the target repositories; Metadata = Read-only; Contents = Read and write for file operations; Administration = Read and write for repository deletion/creation. The list requests owned, collaborator and organization-member repositories; deletion is subject to your GitHub permissions.");
        repositoryNote.setTextSize(12); repositoryNote.setTextColor(0xFF667085); add(repositoryNote, 12);

        section("4. GitHub repository files");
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
        LinearLayout editorRow = new LinearLayout(this);
        editorRow.setOrientation(LinearLayout.HORIZONTAL);
        editorRow.setGravity(Gravity.TOP);
        lineNumberGutter = new TextView(this);
        lineNumberGutter.setText("1");
        lineNumberGutter.setTextSize(13);
        lineNumberGutter.setTextColor(0xFF667085);
        lineNumberGutter.setTypeface(Typeface.MONOSPACE);
        lineNumberGutter.setGravity(Gravity.TOP | Gravity.RIGHT);
        lineNumberGutter.setPadding(dp(7), dp(10), dp(7), dp(10));
        lineNumberGutter.setBackgroundColor(0xFFE9EDF2);
        editorRow.addView(lineNumberGutter, new LinearLayout.LayoutParams(dp(38), -1));
        editorInput = multiline("Remote file content appears here. You can edit it.");
        editorInput.setTypeface(Typeface.MONOSPACE);
        editorInput.setTextSize(13);
        editorInput.setBackgroundColor(0xFFFFFFFF);
        editorInput.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) ->
                lineNumberGutter.scrollTo(0, scrollY));
        editorRow.addView(editorInput, new LinearLayout.LayoutParams(0, dp(280), 1));
        editorInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { updateLineNumbers(); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        add(editorRow, 6);
        updateLineNumbers();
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

        LinearLayout mgitCard = makeCard();
        root.addView(mgitCard, cardParamsForCard());
        activeContainer = mgitCard;
        section("The Mgit Keys");
        TextView mgitNote = label("API-based shortcuts for the selected GitHub repository. These are ATG API actions, not a full local Git client.");
        mgitNote.setTextSize(11); add(mgitNote, 4);
        LinearLayout mgitRow1 = new LinearLayout(this);
        mgitRow1.setOrientation(LinearLayout.HORIZONTAL); add(mgitRow1, 2);
        addMgitCompact(mgitRow1, "Config", v -> showMgitConfig());
        addMgitCompact(mgitRow1, "Delete Remote", v -> {
            clearTargetConfig();
            status("ATG repository destination cleared. The GitHub repository was not deleted.");
        });
        addMgitCompact(mgitRow1, "Add Remote", v -> setProjectRemote());
        LinearLayout mgitRow2 = new LinearLayout(this);
        mgitRow2.setOrientation(LinearLayout.HORIZONTAL); add(mgitRow2, 2);
        addMgitCompact(mgitRow2, "Pull", v -> loadRemoteFiles());
        addMgitCompact(mgitRow2, "Push", v -> startUpload());
        addMgitCompact(mgitRow2, "Commit", v -> startUpload());
        addMgitCompact(mgitRow2, "All To Stage", v -> {
            if (selectAll != null) selectAll.setChecked(true);
            status("All listed local project files selected for the next upload/commit. No Git staging area is used.");
        });
        activeContainer = root;
    }


    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(9), dp(7), dp(9), dp(8));
        card.setBackgroundColor(0xFFFFFFFF);
        return card;
    }
    private LinearLayout.LayoutParams cardParamsForCard() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(3);
        return p;
    }
    private TextView addStatusLamp(LinearLayout row) {
        TextView lamp = label("●");
        lamp.setTextSize(17); lamp.setTextColor(0xFF98A2B3);
        lamp.setPadding(0, 0, dp(7), 0);
        row.addView(lamp);
        return lamp;
    }
    private TextView infoStrip(String message) {
        TextView t = label(message);
        t.setTextSize(11);
        t.setPadding(dp(7), dp(6), dp(7), dp(6));
        t.setBackgroundColor(0xFFF2F4F7);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(4); p.bottomMargin = dp(3);
        t.setLayoutParams(p);
        return t;
    }
    private EditText compactEdit(String hint) {
        EditText e = new EditText(this);
        e.setSingleLine(true); e.setTextSize(12); e.setHint(hint);
        e.setPadding(dp(8), dp(3), dp(8), dp(3));
        e.setBackgroundColor(0xFFF8FAFC);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(39));
        p.topMargin = dp(3); p.bottomMargin = dp(2);
        e.setLayoutParams(p);
        return e;
    }
    private Button compactButton(String title) {
        Button b = button(title);
        b.setTextSize(10); b.setMinHeight(dp(36)); b.setMinimumHeight(dp(36));
        b.setPadding(dp(4), 0, dp(4), 0);
        return b;
    }
    private void addCompact(LinearLayout row, String title, View.OnClickListener click) {
        Button b = compactButton(title);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(38), 1);
        p.setMargins(dp(2), dp(3), dp(2), dp(1));
        row.addView(b, p); b.setOnClickListener(click);
    }
    private void addMgitCompact(LinearLayout row, String title, View.OnClickListener click) {
        Button b = compactButton(title);
        b.setTextColor(0xFF493B00);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFFFE8A3));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(38), 1);
        p.setMargins(dp(2), dp(3), dp(2), dp(1));
        row.addView(b, p); b.setOnClickListener(click);
    }
    private void setCardInfo(TextView target, String message) {
        if (target != null) target.setText(message);
    }
    private void setCardLamp(TextView lamp, int color, boolean blink) {
        if (lamp == null) return;
        lamp.clearAnimation();
        lamp.setTextColor(color);
        if (blink) {
            android.view.animation.AlphaAnimation a =
                    new android.view.animation.AlphaAnimation(1f, 0.12f);
            a.setDuration(450);
            a.setRepeatMode(android.view.animation.Animation.REVERSE);
            boolean running = color == 0xFF1769D2;
            a.setRepeatCount(running ? android.view.animation.Animation.INFINITE : 13);
            lamp.startAnimation(a);
            if (!running) {
                lamp.postDelayed(() -> {
                    lamp.clearAnimation(); lamp.setAlpha(1f); lamp.setTextColor(0xFF98A2B3);
                }, 7000);
            }
        }
    }
    private void setAutoState(String message, int color, boolean blink) {
        setCardInfo(autoWorkInfo, message); setCardLamp(autoWorkLamp, color, blink);
    }
    private void setNewProjectState(String message, int color, boolean blink) {
        setCardInfo(newProjectInfo, message); setCardLamp(newProjectLamp, color, blink);
    }
    private String buildDeleteConfirmation(List<String> targets) {
        StringBuilder b = new StringBuilder("DELETE ").append(targets.size());
        for (String name : targets) b.append("\n").append(name);
        return b.toString();
    }
    private void updateLineNumbers() {
        if (lineNumberGutter == null || editorInput == null) return;
        int count = Math.max(1, editorInput.getText().toString().split("\\n", -1).length);
        StringBuilder b = new StringBuilder();
        for (int i = 1; i <= count; i++) {
            if (i > 1) b.append('\n');
            b.append(i);
        }
        lineNumberGutter.setText(b.toString());
    }
    private void chooseAawpPackage() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("*/*");
        startActivityForResult(pick, PICK_AAWP_PACKAGE);
        setAutoState("Choose an AAWP JSON package. The package will be validated and previewed before execution.",
                0xFF1769D2, true);
    }

    private void createRemoteFileDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(6), dp(18), 0);
        EditText path = compactEdit("Repository path, e.g. app/src/Example.txt");
        EditText content = multiline("New file content");
        content.setMinLines(5);
        box.addView(path); box.addView(content);
        new AlertDialog.Builder(this).setTitle("Create New Repository File").setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue", (d,w) -> {
                String target = path.getText().toString().trim();
                String body = content.getText().toString();
                if (!safeRepoPath(target)) { setAutoState("Invalid repository path. No file was created.", 0xFFB42318, true); return; }
                new AlertDialog.Builder(this).setTitle("Confirm file creation")
                    .setMessage("Create " + target + " in " + repoInput.getText().toString().trim() + "?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Create", (dd,ww) -> {
                        try {
                            GitHubApi client = api();
                            setAutoState("Creating " + target + "...", 0xFF1769D2, true);
                            worker.execute(() -> {
                                try {
                                    JSONObject existing = null;
                                    try { existing = client.getFile(target); } catch (Exception ex) {
                                        if (!String.valueOf(ex.getMessage()).contains("404")) throw ex;
                                    }
                                    if (existing != null) throw new IOException("A file already exists at this path.");
                                    client.putFile(target, body, null, "Create " + target + " with ATG");
                                    runOnUiThread(() -> { setAutoState("Created " + target + " successfully.", 0xFF16803C, true); loadRemoteFiles(); });
                                } catch (Exception ex) {
                                    runOnUiThread(() -> setAutoState("Create file failed: " + safeMessage(ex), 0xFFB42318, true));
                                }
                            });
                        } catch (Exception ex) { setAutoState("Cannot create file: " + safeMessage(ex), 0xFFB42318, true); }
                    }).show();
            }).show();
    }
    private void createRemoteFolderDialog() {
        EditText path = compactEdit("Folder path, e.g. app/src/newfolder");
        new AlertDialog.Builder(this).setTitle("Create New Repository Folder").setView(path)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue", (d,w) -> {
                String folder = path.getText().toString().trim();
                if (!safeRepoPath(folder)) { setAutoState("Invalid folder path. No folder was created.", 0xFFB42318, true); return; }
                String marker = folder + "/.gitkeep";
                new AlertDialog.Builder(this).setTitle("Confirm folder creation")
                    .setMessage("GitHub does not store empty folders. ATG will create " + marker + " to keep the folder visible.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Create", (dd,ww) -> {
                        try {
                            GitHubApi client = api();
                            setAutoState("Creating folder " + folder + "...", 0xFF1769D2, true);
                            worker.execute(() -> {
                                try {
                                    JSONObject existing = null;
                                    try { existing = client.getFile(marker); } catch (Exception ex) {
                                        if (!String.valueOf(ex.getMessage()).contains("404")) throw ex;
                                    }
                                    if (existing != null) throw new IOException("Folder marker already exists.");
                                    client.putFile(marker, "", null, "Create folder " + folder);
                                    runOnUiThread(() -> { setAutoState("Created folder " + folder + " using .gitkeep.", 0xFF16803C, true); loadRemoteFiles(); });
                                } catch (Exception ex) {
                                    runOnUiThread(() -> setAutoState("Create folder failed: " + safeMessage(ex), 0xFFB42318, true));
                                }
                            });
                        } catch (Exception ex) { setAutoState("Cannot create folder: " + safeMessage(ex), 0xFFB42318, true); }
                    }).show();
            }).show();
    }

    private void showAawpFormatHelp() {
        String sample = "{\n"
                + "  \"repository\": \"owner/repo\",\n"
                + "  \"branch\": \"main\",\n"
                + "  \"operations\": [\n"
                + "    { \"action\": \"ADD\", \"path\": \"README.md\", \"content\": \"text\" },\n"
                + "    { \"action\": \"REPLACE\", \"path\": \"file.txt\", \"content\": \"new text\" },\n"
                + "    { \"action\": \"DELETE\", \"path\": \"old.txt\" },\n"
                + "    { \"action\": \"MOVE\", \"from\": \"old.txt\", \"to\": \"new.txt\" },\n"
                + "    { \"action\": \"CREATE FOLDER\", \"path\": \"new-folder\" },\n"
                + "    { \"action\": \"EDIT\", \"path\": \"existing.txt\", \"content\": \"updated\" },\n"
                + "    { \"action\": \"ADD FEATURE\", \"files\": [{\"path\": \"feature.txt\", \"content\": \"new\"}] },\n"
                + "    { \"action\": \"BUILD\" }\n"
                + "  ]\n}\n\n"
                + "Paths must stay inside the selected repository. ADD/REPLACE content is plain UTF-8 text. "
                + "Each operation is committed separately; keep packages small.";
        new AlertDialog.Builder(this).setTitle("AAWP package format")
                .setMessage("Load a JSON file with this structure:\n\n" + sample)
                .setPositiveButton("OK", null).show();
    }
    private boolean safeRepoPath(String path) {
        if (path == null || path.trim().isEmpty()) return false;
        String p = path.replace('\\', '/');
        if (p.startsWith("/") || p.matches("^[A-Za-z]:.*")) return false;
        for (String part : p.split("/")) if (part.equals("..") || part.equals(".") || part.isEmpty()) return false;
        return true;
    }
    private void previewAawp() {
        if (loadedAawpPackage == null) {
            setAutoState("No valid AAWP package loaded. Use Load, then Preview.", 0xFFB42318, true);
            return;
        }
        try {
            JSONArray ops = loadedAawpPackage.getJSONArray("operations");
            if (ops.length() == 0 || ops.length() > 100) throw new IllegalArgumentException("Package must contain 1 to 100 operations.");
            StringBuilder preview = new StringBuilder("Package: ").append(loadedAawpName).append("\n");
            preview.append("Target: ").append(loadedAawpPackage.optString("repository", "(use current repository)"))
                    .append("\nOperations: ").append(ops.length()).append("\n\n");
            for (int i = 0; i < ops.length(); i++) {
                JSONObject op = ops.getJSONObject(i);
                String action = op.optString("action", "").trim().toUpperCase(Locale.ROOT);
                if (action.equals("UPDATE CONFIG") && i != 0)
                    throw new IllegalArgumentException("UPDATE CONFIG must be the first operation in an AAWP package.");
                if (!Arrays.asList("ADD","REPLACE","EDIT","DELETE","MOVE","RENAME","CREATE FOLDER","UPDATE CONFIG","ADD FEATURE","BUILD").contains(action))
                    throw new IllegalArgumentException("Unsupported operation at item " + (i + 1) + ": " + action);
                String path = op.optString("path", "");
                if (!Arrays.asList("UPDATE CONFIG","MOVE","RENAME","ADD FEATURE","BUILD").contains(action) && !safeRepoPath(path))
                    throw new IllegalArgumentException("Unsafe or invalid path at item " + (i + 1) + ".");
                if ((action.equals("ADD") || action.equals("REPLACE") || action.equals("EDIT")) && !op.has("content"))
                    throw new IllegalArgumentException("Missing content at item " + (i + 1) + ".");
                if (action.equals("ADD FEATURE")) {
                    JSONArray featureFiles = op.optJSONArray("files");
                    if (featureFiles == null || featureFiles.length() == 0 || featureFiles.length() > 50)
                        throw new IllegalArgumentException("ADD FEATURE needs 1 to 50 files at item " + (i + 1) + ".");
                    for (int f = 0; f < featureFiles.length(); f++) {
                        JSONObject featureFile = featureFiles.getJSONObject(f);
                        String featureAction = featureFile.optString("action", "ADD").toUpperCase(Locale.ROOT);
                        if (!featureAction.equals("ADD") && !featureAction.equals("REPLACE"))
                            throw new IllegalArgumentException("ADD FEATURE file action must be ADD or REPLACE.");
                        if (!safeRepoPath(featureFile.optString("path","")) || !featureFile.has("content"))
                            throw new IllegalArgumentException("Invalid ADD FEATURE file at item " + (i + 1) + ".");
                    }
                }
                if (action.equals("MOVE") || action.equals("RENAME")) {
                    if (!safeRepoPath(op.optString("from","")) || !safeRepoPath(op.optString("to","")))
                        throw new IllegalArgumentException("Invalid source/destination path at item " + (i + 1) + ".");
                }
                preview.append(i + 1).append(". ").append(action).append("  ")
                    .append(action.equals("MOVE") || action.equals("RENAME") ? op.optString("from") + " -> " + op.optString("to") : path)
                    .append("\n");
                if (action.equals("ADD FEATURE")) {
                    JSONArray featureFiles = op.getJSONArray("files");
                    for (int f = 0; f < featureFiles.length(); f++)
                        preview.append("   + ").append(featureFiles.getJSONObject(f).optString("path")).append("\n");
                }
                if (action.equals("BUILD")) preview.append("   GitHub Actions workflow dispatch (android.yml)\n");
            }
            final String previewText = preview.toString();
            new AlertDialog.Builder(this).setTitle("AAWP Change Preview")
                .setMessage(previewText + "\\nNo changes have been applied yet. Continue to final confirmation?")
                .setNegativeButton("Cancel", (d,w) -> setAutoState("Preview cancelled. No repository changes were made.", 0xFF98A2B3, false))
                .setPositiveButton("Review & Apply", (d,w) -> confirmAawpApply(previewText))
                .show();
            setAutoState("Package validated. Review the operation list and confirm before applying.", 0xFF16803C, true);
        } catch (Exception e) {
            setAutoState("Package validation failed: " + safeMessage(e), 0xFFB42318, true);
        }
    }
    private void confirmAawpApply(String previewText) {
        new AlertDialog.Builder(this).setTitle("Confirm AAWP execution")
            .setMessage("This will change the selected GitHub repository. Existing text files are backed up locally before replacement/deletion where possible.\\n\\n" + previewText)
            .setNegativeButton("Cancel", (d,w) -> setAutoState("Execution cancelled. No changes were made.", 0xFF98A2B3, false))
            .setPositiveButton("Apply Changes", (d,w) -> executeAawp())
            .show();
    }
    private void executeAawp() {
        final GitHubApi client;
        final JSONArray ops = loadedAawpPackage.optJSONArray("operations");
        try {
            String target = loadedAawpPackage.optString("repository", "").trim();
            String branch = loadedAawpPackage.optString("branch", "").trim();
            if (ops != null && ops.length() > 0) {
                JSONObject first = ops.getJSONObject(0);
                if ("UPDATE CONFIG".equalsIgnoreCase(first.optString("action", "").trim())) {
                    if (!first.optString("repository", "").trim().isEmpty()) target = first.optString("repository").trim();
                    if (!first.optString("branch", "").trim().isEmpty()) branch = first.optString("branch").trim();
                }
            }
            if (!target.isEmpty()) repoInput.setText(target);
            if (!branch.isEmpty()) branchInput.setText(branch);
            saveTargetConfig();
            client = api();
        } catch (Exception e) { setAutoState("Cannot execute: " + safeMessage(e), 0xFFB42318, true); return; }
        setAutoState("Applying " + ops.length() + " operation(s)...", 0xFF1769D2, true);
        worker.execute(() -> {
            int ok = 0; ArrayList<String> failures = new ArrayList<>();
            for (int i = 0; i < ops.length(); i++) {
                try {
                    JSONObject op = ops.getJSONObject(i);
                    String action = op.optString("action","").trim().toUpperCase(Locale.ROOT);
                    if (action.equals("UPDATE CONFIG")) {
                        String repo = op.optString("repository", "");
                        String branchName = op.optString("branch", "");
                        if (!repo.isEmpty()) runOnUiThread(() -> repoInput.setText(repo));
                        if (!branchName.isEmpty()) runOnUiThread(() -> branchInput.setText(branchName));
                    } else if (action.equals("ADD") || action.equals("REPLACE") || action.equals("EDIT")) {
                        String path = op.getString("path");
                        JSONObject existing = null;
                        try { existing = client.getFile(path); } catch (Exception e) {
                            if (!String.valueOf(e.getMessage()).contains("404")) throw e;
                        }
                        if (action.equals("ADD") && existing != null) throw new IOException("ADD target already exists: " + path);
                        if ((action.equals("REPLACE") || action.equals("EDIT")) && existing == null)
                            throw new IOException(action + " target does not exist: " + path);
                        if (existing != null) backupRemoteText(path, existing);
                        String sha = existing == null ? null : existing.optString("sha", null);
                        client.putFile(path, op.getString("content"), sha, "AAWP " + action + " " + path);
                    } else if (action.equals("ADD FEATURE")) {
                        JSONArray featureFiles = op.getJSONArray("files");
                        for (int f = 0; f < featureFiles.length(); f++) {
                            JSONObject featureFile = featureFiles.getJSONObject(f);
                            String path = featureFile.getString("path");
                            String fileAction = featureFile.optString("action", "ADD").toUpperCase(Locale.ROOT);
                            if (!fileAction.equals("ADD") && !fileAction.equals("REPLACE"))
                                throw new IOException("ADD FEATURE file action must be ADD or REPLACE: " + path);
                            JSONObject existing = null;
                            try { existing = client.getFile(path); } catch (Exception e) {
                                if (!String.valueOf(e.getMessage()).contains("404")) throw e;
                            }
                            if (fileAction.equals("ADD") && existing != null) throw new IOException("Feature file already exists: " + path);
                            if (fileAction.equals("REPLACE") && existing == null) throw new IOException("Feature replacement target missing: " + path);
                            if (existing != null) backupRemoteText(path, existing);
                            client.putFile(path, featureFile.getString("content"),
                                    existing == null ? null : existing.optString("sha", null),
                                    "AAWP ADD FEATURE " + path);
                        }
                    } else if (action.equals("BUILD")) {
                        JSONObject body = new JSONObject();
                        body.put("ref", client.branch);
                        client.request("POST", "/repos/" + client.enc(client.owner) + "/" + client.enc(client.repository)
                                + "/actions/workflows/android.yml/dispatches", body);
                    } else if (action.equals("DELETE")) {
                        String path = op.getString("path");
                        JSONObject existing = client.getFile(path);
                        backupRemoteText(path, existing);
                        client.deleteFile(path, existing.getString("sha"), "AAWP DELETE " + path);
                    } else if (action.equals("CREATE FOLDER")) {
                        String folder = op.getString("path");
                        String marker = folder + "/.gitkeep";
                        JSONObject existing = null;
                        try { existing = client.getFile(marker); } catch (Exception e) {
                            if (!String.valueOf(e.getMessage()).contains("404")) throw e;
                        }
                        if (existing == null) client.putFile(marker, "", null, "AAWP create folder " + folder);
                    } else if (action.equals("MOVE") || action.equals("RENAME")) {
                        String from = op.getString("from"), to = op.getString("to");
                        JSONObject existing = client.getFile(from);
                        String content = new String(android.util.Base64.decode(existing.getString("content").replaceAll("\\s",""), android.util.Base64.DEFAULT), StandardCharsets.UTF_8);
                        JSONObject dest = null;
                        try { dest = client.getFile(to); } catch (Exception e) {
                            if (!String.valueOf(e.getMessage()).contains("404")) throw e;
                        }
                        if (dest != null) throw new IOException("Destination already exists: " + to);
                        backupRemoteText(from, existing);
                        client.putFile(to, content, null, "AAWP MOVE " + from + " to " + to);
                        client.deleteFile(from, existing.getString("sha"), "AAWP MOVE remove " + from);
                    }
                    ok++;
                    final int completed = ok;
                    runOnUiThread(() -> setCardInfo(autoWorkInfo, "Applying AAWP changes: " + completed + "/" + ops.length() + " completed."));
                } catch (Exception e) { failures.add("Item " + (i + 1) + ": " + safeMessage(e)); break; }
            }
            final int completed = ok;
            runOnUiThread(() -> {
                String result = "AAWP finished: " + completed + "/" + ops.length() + " operation(s) completed.";
                if (!failures.isEmpty()) result += " Stopped after error: " + failures.get(0);
                setAutoState(result, failures.isEmpty() ? 0xFF16803C : 0xFFB42318, true);
                status(result);
                if (failures.isEmpty()) loadRemoteFiles();
            });
        });
    }
    private void backupRemoteText(String path, JSONObject file) throws Exception {
        String encoded = file.optString("content", "");
        if (encoded.isEmpty()) return;
        byte[] bytes = android.util.Base64.decode(encoded.replaceAll("\\\\s",""), android.util.Base64.DEFAULT);
        File dir = new File(getFilesDir(), "atg_backups");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create local backup folder.");
        String safe = path.replaceAll("[^A-Za-z0-9._-]", "_");
        File backup = new File(dir, System.currentTimeMillis() + "_" + safe + ".bak");
        try (FileOutputStream out = new FileOutputStream(backup)) { out.write(bytes); }
    }

    private void chooseNewProjectFolder() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick, PICK_NEW_PROJECT_FOLDER);
        setNewProjectState("Choose a parent folder for the new local Android project.", 0xFF1769D2, true);
    }
    private LinkedHashMap<String, String> createLocalAndroidScaffold(String projectName, String packageName) throws Exception {
        String packagePath = packageName.replace('.', '/');
        LinkedHashMap<String, String> files = new LinkedHashMap<>();
        files.put("settings.gradle", "pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }\n"
                + "dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }\n"
                + "rootProject.name = \"" + projectName + "\"\ninclude ':app'\n");
        files.put("build.gradle", "plugins { id 'com.android.application' version '8.6.1' apply false }\n");
        files.put("gradle.properties", "org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8\nandroid.useAndroidX=true\n");
        files.put(".gitignore", ".gradle/\nbuild/\nlocal.properties\n.idea/\n*.iml\n");
        files.put(".github/workflows/android.yml",
                "name: Android Build\n\non:\n  push:\n    branches: [\"**\"]\n  workflow_dispatch:\n\n"
                + "permissions:\n  contents: read\n\njobs:\n  build:\n    runs-on: ubuntu-latest\n    steps:\n"
                + "      - uses: actions/checkout@v4\n      - uses: actions/setup-java@v4\n        with:\n"
                + "          distribution: temurin\n          java-version: '17'\n"
                + "      - name: Install Gradle 8.7\n        run: |\n"
                + "          curl -L https://services.gradle.org/distributions/gradle-8.7-bin.zip -o gradle.zip\n"
                + "          unzip -q gradle.zip\n          echo \"$PWD/gradle-8.7/bin\" >> \"$GITHUB_PATH\"\n"
                + "      - name: Build Debug APK\n        run: gradle --no-daemon assembleDebug\n"
                + "      - uses: actions/upload-artifact@v4\n        with:\n"
                + "          name: Android-Debug\n          path: app/build/outputs/apk/debug/*.apk\n");
        files.put("app/build.gradle", "plugins { id 'com.android.application' }\n"
                + "android { namespace '" + packageName + "'; compileSdk 35; defaultConfig { applicationId '" + packageName
                + "'; minSdk 26; targetSdk 35; versionCode 1; versionName '1.0' } }\n");
        files.put("app/src/main/AndroidManifest.xml", "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"><application android:theme=\"@android:style/Theme.Material.Light.NoActionBar\" android:label=\""
                + projectName + "\"><activity android:name=\".MainActivity\" android:exported=\"true\"><intent-filter><action android:name=\"android.intent.action.MAIN\"/><category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter></activity></application></manifest>\n");
        files.put("app/src/main/java/" + packagePath + "/MainActivity.java", "package " + packageName + ";\n\n"
                + "import android.app.Activity;\nimport android.os.Bundle;\nimport android.widget.TextView;\n\n"
                + "public class MainActivity extends Activity {\n"
                + "    @Override protected void onCreate(Bundle state) {\n"
                + "        super.onCreate(state);\n"
                + "        TextView view = new TextView(this);\n"
                + "        view.setText(\"" + projectName + "\");\n"
                + "        view.setTextSize(22);\n"
                + "        setContentView(view);\n"
                + "    }\n}\n");
        if (newProjectParentFolder != null) {
            DocumentFile projectDir = newProjectParentFolder.findFile(projectName);
            if (projectDir != null) throw new IOException("A local folder with this project name already exists. Choose another name or folder.");
            projectDir = newProjectParentFolder.createDirectory(projectName);
            if (projectDir == null) throw new IOException("Could not create the local project directory.");
            for (Map.Entry<String, String> entry : files.entrySet()) {
                String[] parts = entry.getKey().split("/");
                DocumentFile parent = projectDir;
                for (int i = 0; i < parts.length - 1; i++) {
                    DocumentFile child = parent.findFile(parts[i]);
                    if (child == null) child = parent.createDirectory(parts[i]);
                    if (child == null) throw new IOException("Could not create folder: " + parts[i]);
                    parent = child;
                }
                DocumentFile file = parent.createFile("text/plain", parts[parts.length - 1]);
                if (file == null) throw new IOException("Could not create file: " + entry.getKey());
                try (OutputStream out = getContentResolver().openOutputStream(file.getUri())) {
                    if (out == null) throw new IOException("Cannot write " + entry.getKey());
                    out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                }
            }
        }
        return files;
    }
    private void createNewGitHubProject() {
        String name = newProjectNameInput.getText().toString().trim();
        if (name.isEmpty() || !name.matches("[A-Za-z0-9._-]+")) {
            setNewProjectState("Enter a valid repository name (letters, numbers, dot, dash, underscore).", 0xFFB42318, true); return;
        }
        String token = currentToken();
        if (token == null || token.trim().isEmpty()) {
            setNewProjectState("Save a GitHub token first. Creating a repository requires repository creation permission.", 0xFFB42318, true); return;
        }
        final String description = newProjectDescriptionInput.getText().toString().trim();
        final String packageName = newProjectPackageInput.getText().toString().trim();
        if (!packageName.isEmpty() && !packageName.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")) {
            setNewProjectState("Invalid Java package name. Example: com.example.myapp", 0xFFB42318, true); return;
        }
        final boolean isPrivate = newProjectPrivateInput.isChecked();
        new AlertDialog.Builder(this).setTitle("Create New GitHub Repository")
            .setMessage("Create repository '" + name + "' in your authenticated GitHub account?\\nVisibility: " + (isPrivate ? "Private" : "Public") + "\\nThe operation creates a remote GitHub repository and initializes its default branch.")
            .setNegativeButton("Cancel", (d,w) -> {})
            .setPositiveButton("Create", (d,w) -> {
                setNewProjectState("Creating GitHub repository " + name + "...", 0xFF1769D2, true);
                worker.execute(() -> {
                    try {
                        GitHubApi client = new GitHubApi(token.trim(), "", "", "main");
                        JSONObject body = new JSONObject();
                        body.put("name", name); body.put("description", description);
                        body.put("private", isPrivate); body.put("auto_init", true);
                        JSONObject created = client.request("POST", "/user/repos", body);
                        String fullName = created.optString("full_name", name);
                        String defaultBranch = created.optString("default_branch", "main");
                        String localResult = "";
                        if (!packageName.isEmpty()) {
                            try {
                                LinkedHashMap<String, String> scaffold = createLocalAndroidScaffold(name, packageName);
                                String[] ownerRepo = fullName.split("/", 2);
                                GitHubApi projectApi = new GitHubApi(token.trim(), ownerRepo[0], ownerRepo[1], defaultBranch);
                                for (Map.Entry<String, String> file : scaffold.entrySet()) {
                                    projectApi.putFile(file.getKey(), file.getValue(), null, "Initialize Android project: " + file.getKey());
                                }
                                localResult = " Android starter files were uploaded to GitHub."
                                        + (newProjectParentFolder == null ? "" : " Local project folder was also created.");
                            } catch (Exception scaffoldError) {
                                localResult = " Repository exists, but starter project setup was incomplete: " + safeMessage(scaffoldError);
                            }
                        }
                        final String scaffoldMessage = localResult;
                        runOnUiThread(() -> {
                            repoInput.setText(fullName); branchInput.setText(defaultBranch);
                            saveTargetConfig();
                            boolean partialFailure = scaffoldMessage.contains("incomplete");
                            setNewProjectState((partialFailure ? "Partial failure: " : "Success: ") + "created " + fullName
                                    + ". ATG API destination configured." + scaffoldMessage,
                                    partialFailure ? 0xFFB42318 : 0xFF16803C, true);
                            status("New repository created: " + fullName);
                            loadRepositories();
                        });
                    } catch (Exception e) {
                        runOnUiThread(() -> setNewProjectState("Creation failed: " + safeMessage(e), 0xFFB42318, true));
                    }
                });
            }).show();
    }
    private void manualProjectSetup() {
        String name = newProjectNameInput.getText().toString().trim();
        if (name.isEmpty()) { setNewProjectState("Enter the repository name first.", 0xFFB42318, true); return; }
        String owner = "";
        try { owner = repoParts()[0]; } catch (Exception ignored) {}
        if (owner.isEmpty()) { setNewProjectState("Enter an existing owner/repository in the Repository field below, then use Config and Remote.", 0xFFB42318, true); return; }
        repoInput.setText(owner + "/" + name);
        saveTargetConfig();
        setNewProjectState("Manual setup prepared. Review Repository and Branch fields, then save/configure as required.", 0xFF16803C, true);
    }
    private void setProjectConfig() {
        String name = newProjectNameInput.getText().toString().trim();
        if (name.isEmpty()) { setNewProjectState("Enter a project/repository name.", 0xFFB42318, true); return; }
        String owner;
        try { owner = repoParts()[0]; } catch (Exception e) {
            setNewProjectState("Set the owner in Repository field below (owner/existing-repo) first.", 0xFFB42318, true); return;
        }
        repoInput.setText(owner + "/" + name);
        saveTargetConfig();
        setNewProjectState("ATG Config target set to " + owner + "/" + name + ". This is the app's API target, not local .git/config.", 0xFF16803C, true);
    }
    private void showMgitConfig() {
        try {
            String[] target = repoParts();
            String branch = currentBranch();
            status("ATG Config: repository=" + target[0] + "/" + target[1] + ", branch=" + branch
                    + ". This is the API target configuration, not a local .git/config file.");
        } catch (Exception e) { status("Config requires a valid owner/repository and branch: " + safeMessage(e)); }
    }
    private void setProjectRemote() {
        String full = repoInput.getText().toString().trim();
        try {
            String[] parts = full.split("/", 2);
            if (parts.length != 2 || parts[0].isEmpty() || parts[1].isEmpty()) throw new IllegalArgumentException();
            saveTargetConfig();
            setNewProjectState("ATG Remote destination set to https://github.com/" + full + ". This stores the API destination in ATG; it does not create a local Git remote.", 0xFF16803C, true);
        } catch (Exception e) { setNewProjectState("Enter owner/repository in the Repository field first.", 0xFFB42318, true); }
    }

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
        TextView t = new TextView(this); t.setText(text); t.setTextSize(17);
        t.setTypeface(null, Typeface.BOLD); t.setTextColor(0xFF1D3557);
        t.setPadding(0, dp(12), 0, dp(6)); add(t, 4);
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
        Button b = new Button(this); b.setText(text); b.setAllCaps(false); b.setTextSize(10);
        b.setTextColor(0xFFFFFFFF);
        b.setMinHeight(dp(36)); b.setMinimumHeight(dp(36));
        b.setPadding(dp(4), 0, dp(4), 0);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF2457A6)); return b;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_NEW_PROJECT_FOLDER && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) {}
            newProjectParentFolder = DocumentFile.fromTreeUri(this, uri);
            setNewProjectState(newProjectParentFolder == null ? "Could not access selected local folder."
                    : "Local project parent: " + newProjectParentFolder.getName(), 0xFF16803C, true);
        }
        if (requestCode == PICK_AAWP_PACKAGE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            try (InputStream in = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                if (in == null) throw new IOException("Cannot open selected package.");
                byte[] buffer = new byte[8192]; int n;
                while ((n = in.read(buffer)) != -1) {
                    if (out.size() + n > 2 * 1024 * 1024) throw new IOException("AAWP package exceeds 2 MB.");
                    out.write(buffer, 0, n);
                }
                loadedAawpPackage = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
                loadedAawpName = uri.getLastPathSegment() == null ? "AAWP package" : uri.getLastPathSegment();
                setAutoState("Loaded " + loadedAawpName + ". Tap Preview to validate the instructions. No changes have been made.", 0xFF16803C, true);
            } catch (Exception e) {
                loadedAawpPackage = null;
                setAutoState("Could not load AAWP package: " + safeMessage(e), 0xFFB42318, true);
            }
        }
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
    private void saveTargetConfig() {
        if (repoInput == null || branchInput == null) return;
        getSharedPreferences("atg_target", MODE_PRIVATE).edit()
                .putString("repository", repoInput.getText().toString().trim())
                .putString("branch", branchInput.getText().toString().trim())
                .apply();
    }
    private void restoreTargetConfig() {
        android.content.SharedPreferences prefs = getSharedPreferences("atg_target", MODE_PRIVATE);
        String repository = prefs.getString("repository", "");
        String branch = prefs.getString("branch", "main");
        if (repoInput != null) repoInput.setText(repository);
        if (branchInput != null) branchInput.setText(branch);
    }
    private void clearTargetConfig() {
        if (repoInput != null) repoInput.setText("");
        if (branchInput != null) branchInput.setText("main");
        getSharedPreferences("atg_target", MODE_PRIVATE).edit().clear().apply();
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
                    status("Loaded " + loaded.size() + " accessible repository/repositories (owned, collaborator and organization member). Deletion requires admin permission.");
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
            cb.setText(repo.fullName + "  •  " + repo.visibility + "  •  " +
                    (repo.canAdmin ? "Admin" : "No admin") + "  •  default: " +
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
        ArrayList<String> one = new ArrayList<>(Collections.singletonList(fullName));
        confirmRepositoryTargets(one, buildDeleteConfirmation(one));
    }

    private void confirmRepositoryDeletion(boolean all) {
        ArrayList<String> targets = new ArrayList<>();
        if (all) {
            for (RepositoryEntry r : repositories) targets.add(r.fullName);
        } else {
            for (RepositoryEntry r : repositories) if (selectedRepositories.contains(r.fullName)) targets.add(r.fullName);
        }
        if (targets.isEmpty()) { status(all ? "No repositories are loaded." : "Select at least one repository."); return; }
        String required = buildDeleteConfirmation(targets);
        confirmRepositoryTargets(targets, required);
    }

    private void confirmRepositoryTargets(ArrayList<String> targets, String required) {
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < targets.size(); i++) names.append(targets.get(i)).append("\n");
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        TextView warning = label("This permanently deletes the selected GitHub repositories, including their issues, settings and repository history. This cannot be undone from ATG.\n\nSelected repositories:\n" + names + "\nType the complete confirmation text exactly as shown:");
        box.addView(warning);
        EditText confirmation = new EditText(this);
        confirmation.setSingleLine(true); confirmation.setTextSize(14);
        confirmation.setHint("Confirmation phrase is filled automatically");
        confirmation.setText(required);
        confirmation.setSingleLine(false);
        confirmation.setMinLines(Math.min(5, Math.max(2, required.split("\\n").length)));
        confirmation.setSelection(confirmation.getText().length());
        confirmation.setPadding(dp(12), dp(8), dp(12), dp(8));
        confirmation.setBackgroundColor(0xFFFFFFFF);
        LinearLayout.LayoutParams confirmParams = new LinearLayout.LayoutParams(-1, dp(Math.min(190, 48 + 22 * required.split("\\n").length)));
        confirmParams.topMargin = dp(10); box.addView(confirmation, confirmParams);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("PERMANENT repository deletion")
                .setView(box).setNegativeButton("Cancel", (d,w) -> {})
                .setPositiveButton("Delete permanently", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!required.equals(confirmation.getText().toString().trim())) {
                confirmation.setError("Text does not match. Nothing was deleted."); return;
            }
            dialog.dismiss(); deleteRepositories(new ArrayList<>(targets));
        }));
        dialog.show();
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
                    remoteFileLabel.setText(found.size() + " matching file(s). File-name search covers the full list; content search checks up to 500 eligible text files. Tap a result to open. Sort: " +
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

    private void status(String text) { if (statusLabel != null) statusLabel.setText(text); }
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
                JSONArray items = requestArray("GET", "/user/repos?visibility=all&affiliation=owner,collaborator,organization_member&sort=full_name&direction=asc&per_page=100&page=" + page);
                if (items.length() == 0) break;
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.getJSONObject(i);
                    String full = item.optString("full_name", "");
                    if (full.isEmpty()) continue;
                    String visibility = item.optBoolean("private", false) ? "Private" : "Public";
                    JSONObject permissions = item.optJSONObject("permissions");
                    boolean admin = permissions != null && permissions.optBoolean("admin", false);
                    result.add(new RepositoryEntry(full, visibility, item.optString("default_branch", ""), admin));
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
                    while ((count=in.read(buffer))!=-1) {
                        if (out.size() + count > 15 * 1024 * 1024)
                            throw new IOException("File exceeds ATG's 15 MB per-file safety limit: " + entry.path);
                        out.write(buffer,0,count);
                    }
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
                if (inspected >= 500) continue;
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
