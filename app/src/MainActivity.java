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
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_FOLDER = 41;
    private static final int PICK_SOURCE_TEXT = 75;
    private static final int PICK_REPOSITORY_UPLOAD = 76;
    private static final int PICK_REPOSITORY_PROJECT_FOLDER = 77;
    private static final int CREATE_OUTPUT_REPORT = 89;
    private static final int CREATE_ARTIFACT_FILE = 90;
    private EditText pendingSourceContent;
    private EditText outputReportInput;
    private String pendingOutputSave = "";
    private String latestBuildUrl = "";
    private String pendingArtifactUrl = "";
    private String pendingArtifactToken = "";
    private String pendingSourceLabel = "";
    private static final String KEY_ALIAS = "ATG_GITHUB_TOKEN_KEY";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout root, activeContainer, fileList, remoteList, repositoryList, projectViewList;
    private TextView projectViewSummary;
    private LinearLayout projectCodeActions, projectCodeMoveRow, projectCodeAddRow;
    private int projectViewMode = 0;
    private EditText tokenInput, repoInput, branchInput, messageInput;
    private EditText remotePathInput, searchInput, repositorySearchInput, remoteQuickSearchInput, editorInput, findInput, replaceInput, anchorInput, snippetInput;
    private TextView folderLabel, statusLabel, remoteFileLabel;
    private TextView autoWorkInfo, newProjectInfo, autoWorkLamp, newProjectLamp, lineNumberGutter;
    private TextView pinnedAutoWorkInfo, pinnedNewProjectInfo, pinnedAutoWorkLamp, pinnedNewProjectLamp;
    private EditText newProjectNameInput, newProjectDescriptionInput, newProjectPackageInput;
    private DocumentFile newProjectParentFolder;
    private static final int PICK_NEW_PROJECT_FOLDER = 73;
    private CheckBox newProjectPrivateInput;
    private static final int PICK_AAWP_PACKAGE = 72;
    private static final int PICK_AAWP_SOURCE_FOLDER = 74;
    private DocumentFile aawpSourceFolder;
    private String aawpSourceFolderUri = "";
    private TextView aawpSourceLabel;
    private JSONObject loadedAawpPackage;
    private String loadedAawpName = "";
    private CheckBox selectAll, selectAllRepositories;
    private Spinner repositorySortSpinner, resultSortSpinner;
    private ArrayList<String> lastSearchResults = new ArrayList<>();
    private DocumentFile selectedFolder;
    private DocumentFile importedProjectFolder;
    private final ArrayList<FileEntry> entries = new ArrayList<>();
    private final HashSet<String> selectedPaths = new HashSet<>();
    private final HashMap<String, CheckBox> rowChecks = new HashMap<>();
    private final ArrayList<String> remotePaths = new ArrayList<>();
    private final ArrayList<String> displayedRemotePaths = new ArrayList<>();
    private final HashSet<String> remoteDirectoryPaths = new HashSet<>();
    private final HashSet<String> selectedRemotePaths = new HashSet<>();
    private final ArrayList<String> cutRemotePaths = new ArrayList<>();
    private final HashMap<String, CheckBox> remotePathChecks = new HashMap<>();
    private final ArrayList<RepositoryEntry> repositories = new ArrayList<>();
    private final HashSet<String> selectedRepositories = new HashSet<>();
    private final HashSet<String> selectedProjectPaths = new HashSet<>();
    private final HashMap<String, CheckBox> projectPathChecks = new HashMap<>();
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
        restoreAawpSourceFolder();
    }

    private void buildScreen() {
        // Fixed status dashboard stays visible while the main content scrolls.
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(0xFFF2F3F5);

        LinearLayout pinnedStatus = new LinearLayout(this);
        pinnedStatus.setOrientation(LinearLayout.VERTICAL);
        pinnedStatus.setPadding(dp(10), dp(5), dp(10), dp(5));
        pinnedStatus.setBackgroundColor(0xFFFFFFFF);
        screen.addView(pinnedStatus, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout topActionRow = new LinearLayout(this);
        topActionRow.setOrientation(LinearLayout.HORIZONTAL);
        topActionRow.setGravity(Gravity.CENTER_VERTICAL);
        Button myAccountTop = button("My Account Info");
        Button outputProgramsTop = button("Output Programs");
        Button signInTop = button("Sign in");
        Button signUpTop = button("Sign up");
        Button[] topButtons = {myAccountTop, outputProgramsTop, signInTop, signUpTop};
        for (int index = 0; index < topButtons.length; index++) {
            Button topButton = topButtons[index];
            topButton.setTextSize(9);
            LinearLayout.LayoutParams topButtonParams = new LinearLayout.LayoutParams(0, dp(42), 1);
            if (index > 0) topButtonParams.leftMargin = dp(3);
            topActionRow.addView(topButton, topButtonParams);
        }
        pinnedStatus.addView(topActionRow, new LinearLayout.LayoutParams(-1, -2));
        myAccountTop.setOnClickListener(v -> loadMyAccountInfo());
        signInTop.setOnClickListener(v -> openWebPage("https://github.com/login", "GitHub Sign in opened. After signing in, create or enter a Personal Access Token and save it securely in ATG."));
        signUpTop.setOnClickListener(v -> openWebPage("https://github.com/signup", "GitHub account registration opened in your browser."));
        outputProgramsTop.setOnClickListener(v -> {
            if (outputReportInput != null) outputReportInput.requestFocus();
            status("Output Programs section is below the title. Refresh Latest Build to retrieve the newest GitHub Actions report.");
            if (outputReportInput != null) outputReportInput.getParent().requestChildFocus(outputReportInput, outputReportInput);
        });

        statusLabel = label("Ready.");
        statusLabel.setTextColor(0xFF14532D);
        statusLabel.setTextSize(11);
        statusLabel.setPadding(dp(8), dp(6), dp(8), dp(6));
        statusLabel.setBackgroundColor(0xFFEAF7EE);
        pinnedStatus.addView(statusLabel, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout pinnedAutoRow = makePinnedStatusRow("Auto Work", true);
        pinnedStatus.addView(pinnedAutoRow, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout pinnedNewRow = makePinnedStatusRow("New Project", false);
        pinnedStatus.addView(pinnedNewRow, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(16, 8, 16, 24);
        root.setBackgroundColor(0xFFF2F3F5);
        scroll.addView(root);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(screen);

        TextView title = new TextView(this);
        title.setText("ATG  |  Android to GitHub  |  v3.16");
        title.setTextSize(23); title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFF17243A); add(title, 8);
        TextView subtitle = new TextView(this);
        subtitle.setText("Repository Manager  •  Upload • Edit • Search • Delete");
        subtitle.setTextSize(13); subtitle.setTextColor(0xFF566273); add(subtitle, 6);

        LinearLayout outputCard = makeCard();
        root.addView(outputCard, cardParamsForCard());
        TextView outputTitle = label("Output Programs");
        outputTitle.setTextSize(18); outputTitle.setTypeface(null, Typeface.BOLD);
        outputCard.addView(outputTitle);
        TextView outputHelp = label("Latest GitHub Actions build status, failed job/step details, artifact links, and a field for pasting additional build logs or error reports.");
        outputHelp.setTextSize(12); outputCard.addView(outputHelp);
        outputReportInput = new EditText(this);
        outputReportInput.setHint("Latest build report or paste build errors / logs here...");
        outputReportInput.setTextSize(12);
        outputReportInput.setTypeface(Typeface.MONOSPACE);
        outputReportInput.setGravity(Gravity.TOP | Gravity.START);
        outputReportInput.setMinLines(5); outputReportInput.setMaxLines(14);
        outputReportInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        outputReportInput.setPadding(dp(9), dp(8), dp(9), dp(8));
        outputReportInput.setBackgroundColor(0xFFF4F6F9);
        outputCard.addView(outputReportInput, new LinearLayout.LayoutParams(-1, dp(170)));
        LinearLayout outputActions1 = new LinearLayout(this);
        outputActions1.setOrientation(LinearLayout.HORIZONTAL);
        outputCard.addView(outputActions1);
        addCompact(outputActions1, "Refresh Latest Build", v -> refreshLatestBuildReport());
        addCompact(outputActions1, "Open Build", v -> openLatestBuildOutput());
        LinearLayout outputActions2 = new LinearLayout(this);
        outputActions2.setOrientation(LinearLayout.HORIZONTAL);
        outputCard.addView(outputActions2);
        addCompact(outputActions2, "Download Artifact ZIP", v -> chooseLatestArtifactDownload());
        addCompact(outputActions2, "Copy Report", v -> copyOutputReport());
        addCompact(outputActions2, "Save Report File", v -> saveOutputReport());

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
        autoWorkInfo = infoStrip("Ready. Load an AAWP JSON package to inspect changes. Nothing is applied before confirmation.");
        autoCard.addView(autoWorkInfo);
        // Four numbered AAWP workflow steps, kept in one compact horizontal row.
        LinearLayout aawpStepRow = new LinearLayout(this);
        aawpStepRow.setOrientation(LinearLayout.HORIZONTAL);
        aawpStepRow.setGravity(Gravity.CENTER_VERTICAL);
        autoCard.addView(aawpStepRow);
        addNumberedAawpAction(aawpStepRow, "1", "Load", true, v -> chooseAawpPackage());
        addNumberedAawpAction(aawpStepRow, "2", "Need", false, v -> showAawpRequirements());
        addNumberedAawpAction(aawpStepRow, "3", "Select Folder", false, v -> chooseAawpSourceFolder());
        addNumberedAawpAction(aawpStepRow, "4", "Show Source", false, v -> showAawpSourceFiles());
        Button runAawp = button("Review & Run AAWP");
        runAawp.setOnClickListener(v -> previewAawp());
        autoCard.addView(runAawp);
        aawpSourceLabel = infoStrip("Source folder: not selected. Choose a folder containing the files requested by the AAWP package.");
        autoCard.addView(aawpSourceLabel);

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
        repoInput.setBackgroundColor(0xFFFFF2B8);

        // Empty separator bar below the repository field.
        View repositorySeparator = new View(this);
        repositorySeparator.setBackgroundColor(0xFFE7E9ED);
        LinearLayout.LayoutParams repositorySeparatorParams =
                new LinearLayout.LayoutParams(-1, dp(24));
        repositorySeparatorParams.topMargin = dp(8);
        repositorySeparatorParams.bottomMargin = dp(10);
        transferCard.addView(repositorySeparator, repositorySeparatorParams);

        branchInput = edit("Branch", false); branchInput.setText("main");
        LinearLayout branchQuickRow = new LinearLayout(this);
        branchQuickRow.setOrientation(LinearLayout.HORIZONTAL);
        branchQuickRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView branchQuickLabel = label("Quick branch:");
        branchQuickLabel.setTextSize(11);
        branchQuickRow.addView(branchQuickLabel, new LinearLayout.LayoutParams(-2, -2));
        CheckBox masterBranchCheck = new CheckBox(this);
        masterBranchCheck.setText("master");
        masterBranchCheck.setTextSize(11);
        CheckBox mainBranchCheck = new CheckBox(this);
        mainBranchCheck.setText("main");
        mainBranchCheck.setTextSize(11);
        LinearLayout.LayoutParams branchCheckParams = new LinearLayout.LayoutParams(-2, -2);
        branchCheckParams.leftMargin = dp(8);
        branchQuickRow.addView(masterBranchCheck, branchCheckParams);
        LinearLayout.LayoutParams mainCheckParams = new LinearLayout.LayoutParams(-2, -2);
        mainCheckParams.leftMargin = dp(8);
        branchQuickRow.addView(mainBranchCheck, mainCheckParams);
        final boolean[] updatingBranchChecks = {false};
        masterBranchCheck.setOnCheckedChangeListener((buttonView, checked) -> {
            if (updatingBranchChecks[0] || !checked) return;
            updatingBranchChecks[0] = true;
            mainBranchCheck.setChecked(false);
            branchInput.setText("master");
            updatingBranchChecks[0] = false;
        });
        mainBranchCheck.setOnCheckedChangeListener((buttonView, checked) -> {
            if (updatingBranchChecks[0] || !checked) return;
            updatingBranchChecks[0] = true;
            masterBranchCheck.setChecked(false);
            branchInput.setText("main");
            updatingBranchChecks[0] = false;
        });
        branchInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                String value = text.toString().trim();
                updatingBranchChecks[0] = true;
                masterBranchCheck.setChecked("master".equalsIgnoreCase(value));
                mainBranchCheck.setChecked("main".equalsIgnoreCase(value));
                updatingBranchChecks[0] = false;
            }
            public void afterTextChanged(android.text.Editable text) {}
        });
        mainBranchCheck.setChecked(true);
        add(branchQuickRow, 3);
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

        // Live GitHub project view: placed immediately below the repository list.
        section("GitHub Project View  •  Code / Actions");
        LinearLayout projectViewCard = makeCard();
        root.addView(projectViewCard, cardParamsForCard());
        projectViewSummary = label("Select a repository, enter its owner/repository and load the project view.");
        projectViewSummary.setTextSize(12);
        projectViewSummary.setTextColor(0xFF344054);
        projectViewCard.addView(projectViewSummary);
        LinearLayout projectViewTabs = new LinearLayout(this);
        projectViewTabs.setOrientation(LinearLayout.HORIZONTAL);
        projectViewCard.addView(projectViewTabs);
        projectCodeActions = new LinearLayout(this);
        projectCodeActions.setOrientation(LinearLayout.HORIZONTAL);
        projectViewCard.addView(projectCodeActions);
        projectCodeMoveRow = new LinearLayout(this);
        projectCodeMoveRow.setOrientation(LinearLayout.HORIZONTAL);
        projectViewCard.addView(projectCodeMoveRow);
        Button cutProjectSelected = button("Cut");
        Button moveProjectSelected = button("Paste / Move");
        projectCodeMoveRow.addView(cutProjectSelected, new LinearLayout.LayoutParams(0, dp(40), 1));
        LinearLayout.LayoutParams moveProjectParams = new LinearLayout.LayoutParams(0, dp(40), 1);
        moveProjectParams.leftMargin = dp(6);
        projectCodeMoveRow.addView(moveProjectSelected, moveProjectParams);
        cutProjectSelected.setOnClickListener(v -> {
            if (selectedProjectPaths.isEmpty()) { status("Select one or more Code files before Cut."); return; }
            cutRemotePaths.clear();
            cutRemotePaths.addAll(selectedProjectPaths);
            status(cutRemotePaths.size() + " Code path(s) marked for moving. Use Paste / Move.");
        });
        moveProjectSelected.setOnClickListener(v -> showMoveDestinationDialog());
        projectCodeAddRow = new LinearLayout(this);
        projectCodeAddRow.setOrientation(LinearLayout.HORIZONTAL);
        projectViewCard.addView(projectCodeAddRow);
        Button projectAddFile = button("Add File");
        Button projectRefreshFiles = button("Refresh Code");
        projectCodeAddRow.addView(projectAddFile, new LinearLayout.LayoutParams(0, dp(40), 1));
        LinearLayout.LayoutParams refreshCodeParams = new LinearLayout.LayoutParams(0, dp(40), 1);
        refreshCodeParams.leftMargin = dp(6);
        projectCodeAddRow.addView(projectRefreshFiles, refreshCodeParams);
        projectAddFile.setOnClickListener(v -> createRemoteFileDialog());
        projectRefreshFiles.setOnClickListener(v -> { projectViewMode = 0; loadProjectView(); });
        Button selectProjectAll = button("Select All");
        Button deselectProjectAll = button("Deselect");
        Button openProjectSelected = button("Open");
        Button replaceProjectSelected = button("Replace");
        Button deleteProjectSelected = button("Delete");
        for (Button actionButton : new Button[]{selectProjectAll, deselectProjectAll, openProjectSelected, replaceProjectSelected, deleteProjectSelected}) {
            actionButton.setTextSize(9);
            projectCodeActions.addView(actionButton, new LinearLayout.LayoutParams(0, dp(40), 1));
        }
        selectProjectAll.setOnClickListener(v -> {
            for (String path : new ArrayList<>(projectPathChecks.keySet())) selectedProjectPaths.add(path);
            refreshProjectPathChecks();
        });
        deselectProjectAll.setOnClickListener(v -> {
            selectedProjectPaths.clear();
            refreshProjectPathChecks();
        });
        openProjectSelected.setOnClickListener(v -> {
            if (selectedProjectPaths.size() != 1) { status("Select exactly one Code file to open."); return; }
            String path = selectedProjectPaths.iterator().next();
            remotePathInput.setText(path);
            openRemoteFile();
        });
        replaceProjectSelected.setOnClickListener(v -> {
            if (selectedProjectPaths.size() != 1) { status("Select exactly one Code file to replace."); return; }
            String path = selectedProjectPaths.iterator().next();
            remotePathInput.setText(path);
            showReplaceSourceDialog(path);
        });
        deleteProjectSelected.setOnClickListener(v -> deleteSelectedProjectCodePaths());
        Button codeTab = button("Code");
        Button actionsTab = button("Actions");
        Button refreshProjectView = button("Refresh");
        projectViewTabs.addView(codeTab, new LinearLayout.LayoutParams(0, -2, 1));
        projectViewTabs.addView(actionsTab, new LinearLayout.LayoutParams(0, -2, 1));
        projectViewTabs.addView(refreshProjectView, new LinearLayout.LayoutParams(0, -2, 1));
        projectViewList = listBox();
        ScrollView projectCodeScroll = new ScrollView(this);
        projectCodeScroll.setFillViewport(true);
        projectCodeScroll.setVerticalScrollBarEnabled(true);
        projectCodeScroll.setHorizontalScrollBarEnabled(true);
        projectCodeScroll.addView(projectViewList);
        projectViewCard.addView(projectCodeScroll, new LinearLayout.LayoutParams(-1, dp(230)));
        codeTab.setOnClickListener(v -> { projectViewMode = 0; loadProjectView(); });
        actionsTab.setOnClickListener(v -> { projectViewMode = 1; loadProjectView(); });
        refreshProjectView.setOnClickListener(v -> loadProjectView());

        Button deleteSelectedRepositories = button("Delete Selected Repository / Repositories");
        deleteSelectedRepositories.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFB42318));
        deleteSelectedRepositories.setOnClickListener(v -> confirmRepositoryDeletion(false)); add(deleteSelectedRepositories, 6);
        Button deleteAllRepositories = button("Delete ALL My Listed Repositories");
        deleteAllRepositories.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF8A1C13));
        deleteAllRepositories.setOnClickListener(v -> confirmRepositoryDeletion(true)); add(deleteAllRepositories, 6);
        TextView repositoryNote = label("Token settings: Repository access must include the target repositories; Metadata = Read-only; Contents = Read and write for file operations; Administration = Read and write for repository deletion/creation. The list requests owned, collaborator and organization-member repositories; deletion is subject to your GitHub permissions.");
        repositoryNote.setTextSize(12); repositoryNote.setTextColor(0xFF667085); add(repositoryNote, 12);

        int repositoryFilesStartIndex = root.getChildCount();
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
        LinearLayout remoteDeleteRow = new LinearLayout(this);
        remoteDeleteRow.setOrientation(LinearLayout.HORIZONTAL);
        remoteDeleteRow.setGravity(Gravity.CENTER_VERTICAL);
        CheckBox selectAllRemote = new CheckBox(this);
        selectAllRemote.setText("Select all");
        selectAllRemote.setTextSize(11);
        remoteDeleteRow.addView(selectAllRemote, new LinearLayout.LayoutParams(0, -2, 1));
        Button deselectAllRemote = button("Deselect All");
        deselectAllRemote.setTextSize(9);
        deselectAllRemote.setOnClickListener(v -> {
            selectedRemotePaths.removeAll(displayedRemotePaths);
            selectAllRemote.setOnCheckedChangeListener(null);
            selectAllRemote.setChecked(false);
            selectAllRemote.setOnCheckedChangeListener((button, checked) -> {
                if (checked) selectedRemotePaths.addAll(displayedRemotePaths);
                else selectedRemotePaths.removeAll(displayedRemotePaths);
                refreshRemotePathChecks();
            });
            refreshRemotePathChecks();
        });
        remoteDeleteRow.addView(deselectAllRemote, new LinearLayout.LayoutParams(dp(76), dp(42)));
        Button replaceSelectedRemote = button("Replace");
        replaceSelectedRemote.setTextSize(14);
        replaceSelectedRemote.setTypeface(null, Typeface.BOLD);
        replaceSelectedRemote.setMinHeight(dp(48));
        replaceSelectedRemote.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFFFD166));
        replaceSelectedRemote.setTextColor(0xFF332400);
        replaceSelectedRemote.setOnClickListener(v -> {
            String path = "";
            if (selectedRemotePaths.size() == 1) path = selectedRemotePaths.iterator().next();
            else if (selectedRemotePaths.isEmpty()) path = remotePathInput.getText().toString().trim();
            else { status("Replace works on one file at a time. Select one file or enter its path."); return; }
            if (path.isEmpty() || remoteDirectoryPaths.contains(path)) {
                status("Select one repository file, or enter its path, then press Replace.");
                return;
            }
            showReplaceSourceDialog(path);
        });
        Button deleteSelectedRemote = button("Delete");
        deleteSelectedRemote.setTextSize(11);
        deleteSelectedRemote.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFE5A3A3));
        deleteSelectedRemote.setTextColor(0xFF7A1717);
        deleteSelectedRemote.setOnClickListener(v -> confirmDeleteSelectedRemotePaths());
        LinearLayout.LayoutParams delParams = new LinearLayout.LayoutParams(0, dp(42), 1);
        delParams.leftMargin = dp(4);
        remoteDeleteRow.addView(deleteSelectedRemote, delParams);
        Button cutSelectedRemote = button("Cut");
        cutSelectedRemote.setTextSize(11);
        cutSelectedRemote.setOnClickListener(v -> cutSelectedRemotePaths());
        LinearLayout.LayoutParams cutParams = new LinearLayout.LayoutParams(0, dp(42), 1);
        cutParams.leftMargin = dp(4);
        remoteDeleteRow.addView(cutSelectedRemote, cutParams);
        Button pasteMoveRemote = button("Paste / Move");
        pasteMoveRemote.setTextSize(10);
        pasteMoveRemote.setOnClickListener(v -> showMoveDestinationDialog());
        LinearLayout.LayoutParams moveParams = new LinearLayout.LayoutParams(0, dp(42), 1);
        moveParams.leftMargin = dp(4);
        remoteDeleteRow.addView(pasteMoveRemote, moveParams);
        selectAllRemote.setOnCheckedChangeListener((button, checked) -> {
            if (checked) selectedRemotePaths.addAll(displayedRemotePaths);
            else selectedRemotePaths.removeAll(displayedRemotePaths);
            refreshRemotePathChecks();
        });
        add(remoteDeleteRow, 3);

        // Keep Replace and Save + Commit together as the primary repository-file actions.
        LinearLayout remoteFileActionRow = new LinearLayout(this);
        remoteFileActionRow.setOrientation(LinearLayout.HORIZONTAL);
        remoteFileActionRow.setGravity(Gravity.CENTER_VERTICAL);
        Button saveCommitRemote = button("Save + Commit");
        saveCommitRemote.setTextSize(11);
        saveCommitRemote.setTypeface(null, Typeface.BOLD);
        saveCommitRemote.setMinHeight(dp(48));
        saveCommitRemote.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFB7E4C7));
        saveCommitRemote.setTextColor(0xFF14532D);
        saveCommitRemote.setOnClickListener(v -> {
            String path = remotePathInput.getText().toString().trim();
            if (path.isEmpty()) path = openedRemotePath;
            if (path.isEmpty() && selectedRemotePaths.size() == 1) {
                path = selectedRemotePaths.iterator().next();
                remotePathInput.setText(path);
            }
            if (path.isEmpty() || remoteDirectoryPaths.contains(path)) {
                status("Select or open one repository file before Save + Commit.");
                return;
            }
            if (!path.equals(openedRemotePath)) {
                status("Open the selected file in the editor first, then use Save + Commit.");
                remotePathInput.setText(path);
                openRemoteFile();
                return;
            }
            saveRemoteFile();
        });
        LinearLayout.LayoutParams primaryActionParams = new LinearLayout.LayoutParams(0, dp(48), 1);
        primaryActionParams.setMargins(dp(2), dp(3), dp(3), dp(2));
        remoteFileActionRow.addView(replaceSelectedRemote, primaryActionParams);
        LinearLayout.LayoutParams saveActionParams = new LinearLayout.LayoutParams(0, dp(48), 1);
        saveActionParams.setMargins(dp(3), dp(3), dp(2), dp(2));
        remoteFileActionRow.addView(saveCommitRemote, saveActionParams);
        add(remoteFileActionRow, 3);

        LinearLayout remoteCreateRow = new LinearLayout(this);
        remoteCreateRow.setOrientation(LinearLayout.HORIZONTAL);
        Button addRemoteFile = button("Add File");
        addRemoteFile.setTextSize(10);
        addRemoteFile.setOnClickListener(v -> createRemoteFileDialog());
        Button addRemoteFolder = button("Add Folder");
        addRemoteFolder.setTextSize(10);
        addRemoteFolder.setOnClickListener(v -> createRemoteFolderDialog());
        Button createRemoteFile = button("Create File");
        createRemoteFile.setTextSize(10);
        createRemoteFile.setOnClickListener(v -> createRemoteFileDialog());
        remoteCreateRow.addView(addRemoteFile, new LinearLayout.LayoutParams(0, dp(40), 1));
        remoteCreateRow.addView(addRemoteFolder, new LinearLayout.LayoutParams(0, dp(40), 1));
        remoteCreateRow.addView(createRemoteFile, new LinearLayout.LayoutParams(0, dp(40), 1));
        add(remoteCreateRow, 3);
        Button uploadFullFiles = button("Upload Full File(s)");
        uploadFullFiles.setTextSize(11);
        uploadFullFiles.setTypeface(null, Typeface.BOLD);
        uploadFullFiles.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF2457A6));
        uploadFullFiles.setOnClickListener(v -> chooseRepositoryFilesToUpload());
        add(uploadFullFiles, 3);
        Button loadProjectFolder = button("Load Project Folder");
        loadProjectFolder.setTextSize(12);
        loadProjectFolder.setTypeface(null, Typeface.BOLD);
        loadProjectFolder.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF1769AA));
        loadProjectFolder.setOnClickListener(v -> chooseRepositoryProjectFolder());
        add(loadProjectFolder, 3);
        // Quick search filters the paths already loaded from the selected GitHub repository.
        LinearLayout remoteQuickSearchRow = new LinearLayout(this);
        remoteQuickSearchRow.setOrientation(LinearLayout.HORIZONTAL);
        remoteQuickSearchRow.setGravity(Gravity.CENTER_VERTICAL);
        remoteQuickSearchInput = edit("Search loaded repository files / folders", false);
        remoteQuickSearchRow.addView(remoteQuickSearchInput, new LinearLayout.LayoutParams(0, dp(44), 1));
        Button filterRemotePaths = button("Search");
        filterRemotePaths.setTextSize(10);
        filterRemotePaths.setOnClickListener(v -> filterLoadedRemotePaths());
        remoteQuickSearchRow.addView(filterRemotePaths, new LinearLayout.LayoutParams(dp(78), dp(42)));
        Button clearRemotePathFilter = button("Clear");
        clearRemotePathFilter.setTextSize(10);
        clearRemotePathFilter.setOnClickListener(v -> {
            remoteQuickSearchInput.setText("");
            showRemotePaths(remotePaths);
            remoteFileLabel.setText(remotePaths.size() + " path(s) in repository (files and folders).");
            status("Repository path filter cleared.");
        });
        LinearLayout.LayoutParams clearFilterParams = new LinearLayout.LayoutParams(dp(68), dp(42));
        clearFilterParams.leftMargin = dp(4);
        remoteQuickSearchRow.addView(clearRemotePathFilter, clearFilterParams);
        add(remoteQuickSearchRow, 3);
        remoteList = listBox(); add(remoteList, 8);
        Button openRemote = button("Open Remote File");
        openRemote.setOnClickListener(v -> openRemoteFile()); add(openRemote, 8);
        ArrayList<View> repositoryFileViews = new ArrayList<>();
        while (root.getChildCount() > repositoryFilesStartIndex) {
            View moved = root.getChildAt(repositoryFilesStartIndex);
            root.removeViewAt(repositoryFilesStartIndex);
            repositoryFileViews.add(moved);
        }
        int topInsertIndex = Math.min(2, root.getChildCount());
        for (int i = 0; i < repositoryFileViews.size(); i++) {
            root.addView(repositoryFileViews.get(i), topInsertIndex + i);
        }

        section("5. Code editor and automatic changes");
        LinearLayout editorFrame = new LinearLayout(this);
        editorFrame.setOrientation(LinearLayout.HORIZONTAL);
        editorFrame.setGravity(Gravity.TOP);
        editorFrame.setBackground(new android.graphics.drawable.GradientDrawable() {{
            setColor(0xFFFFFFFF);
            setCornerRadius(dp(3));
            setStroke(dp(1), 0xFFD0D7E2);
        }});
        editorFrame.setClipToPadding(true);
        editorFrame.setPadding(0, 0, 0, 0);

        lineNumberGutter = new TextView(this);
        lineNumberGutter.setText("1");
        lineNumberGutter.setTextSize(13);
        lineNumberGutter.setTextColor(0xFF667085);
        lineNumberGutter.setTypeface(Typeface.MONOSPACE);
        lineNumberGutter.setGravity(Gravity.TOP | Gravity.RIGHT);
        lineNumberGutter.setPadding(dp(7), dp(10), dp(7), dp(10));
        lineNumberGutter.setBackgroundColor(0xFFF0F2F5);
        lineNumberGutter.setIncludeFontPadding(true);
        lineNumberGutter.setFocusable(false);
        lineNumberGutter.setClickable(false);
        lineNumberGutter.setLongClickable(false);
        editorFrame.addView(lineNumberGutter, new LinearLayout.LayoutParams(dp(44), -1));

        editorInput = multiline("Remote file content appears here. You can edit it.");
        editorInput.setTypeface(Typeface.MONOSPACE);
        editorInput.setTextSize(13);
        editorInput.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        editorInput.setPadding(dp(10), dp(10), dp(10), dp(10));
        editorInput.setMinLines(20);
        editorInput.setMaxLines(Integer.MAX_VALUE);
        editorInput.setHorizontallyScrolling(true);
        editorInput.setHorizontalScrollBarEnabled(true);
        editorInput.setVerticalScrollBarEnabled(true);
        editorInput.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        editorInput.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        editorInput.setNestedScrollingEnabled(true);
        editorInput.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) ->
                lineNumberGutter.scrollTo(0, scrollY));
        editorFrame.addView(editorInput, new LinearLayout.LayoutParams(0, dp(430), 1));

        editorInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { updateLineNumbers(); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        // Keep vertical gestures inside the editor so the main page does not steal editor scrolling.
        editorInput.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN ||
                    event.getAction() == android.view.MotionEvent.ACTION_MOVE) {
                android.view.ViewParent parent = v.getParent();
                while (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                    parent = parent.getParent();
                }
            } else if (event.getAction() == android.view.MotionEvent.ACTION_UP ||
                    event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                android.view.ViewParent parent = v.getParent();
                while (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(false);
                    parent = parent.getParent();
                }
            }
            return false;
        });
        Button fullViewButton = button("Full View");
        fullViewButton.setTextSize(11);
        fullViewButton.setOnClickListener(v -> showEditorFullView(editorFrame));
        add(fullViewButton, 6);
        add(editorFrame, 6);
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
    private LinearLayout makePinnedStatusRow(String title, boolean autoWork) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(5), dp(2), dp(5), dp(2));
        TextView lamp = label("●");
        lamp.setTextSize(14);
        lamp.setTextColor(0xFF98A2B3);
        lamp.setPadding(0, 0, dp(5), 0);
        row.addView(lamp, new LinearLayout.LayoutParams(dp(20), -2));
        TextView name = label(title + ":");
        name.setTextSize(10);
        name.setTypeface(null, Typeface.BOLD);
        name.setTextColor(0xFF344054);
        row.addView(name, new LinearLayout.LayoutParams(dp(76), -2));
        TextView message = label(autoWork
                ? "Ready. Load an AAWP JSON package to inspect changes."
                : "Ready. Create or configure a GitHub project.");
        message.setTextSize(10);
        message.setPadding(dp(6), dp(4), dp(6), dp(4));
        message.setBackgroundColor(0xFFF2F4F7);
        row.addView(message, new LinearLayout.LayoutParams(0, -2, 1));
        if (autoWork) {
            pinnedAutoWorkLamp = lamp;
            pinnedAutoWorkInfo = message;
        } else {
            pinnedNewProjectLamp = lamp;
            pinnedNewProjectInfo = message;
        }
        return row;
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
        b.setTextSize(10); b.setMinHeight(dp(42)); b.setMinimumHeight(dp(42));
        b.setPadding(dp(4), 0, dp(4), 0);
        return b;
    }
    private void addCompact(LinearLayout row, String title, View.OnClickListener click) {
        Button b = compactButton(title);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(42), 1);
        p.setMargins(dp(2), dp(3), dp(2), dp(1));
        row.addView(b, p); b.setOnClickListener(click);
    }
    private void addNumberedAawpAction(LinearLayout row, String number, String title,
                                       boolean primary, View.OnClickListener click) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(0, -2, 1);
        itemParams.setMargins(dp(1), dp(2), dp(1), dp(2));
        row.addView(item, itemParams);
        TextView step = new TextView(this);
        step.setText(number);
        step.setTextSize(11);
        step.setTypeface(null, Typeface.BOLD);
        step.setTextColor(0xFF344054);
        step.setGravity(Gravity.CENTER);
        item.addView(step, new LinearLayout.LayoutParams(-1, dp(18)));
        Button action = compactButton(title);
        action.setSingleLine(false);
        action.setMaxLines(2);
        action.setGravity(Gravity.CENTER);
        action.setTextSize(primary ? 10 : 8);
        action.setMinHeight(dp(primary ? 46 : 42));
        action.setMinimumHeight(dp(primary ? 46 : 42));
        action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                primary ? 0xFFD63384 : 0xFFE6EAF0));
        if (primary) action.setTextColor(0xFFFFFFFF);
        else action.setTextColor(0xFF263445);
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, dp(primary ? 46 : 42));
        buttonParams.topMargin = dp(2);
        item.addView(action, buttonParams);
        action.setOnClickListener(click);
    }
    private void addMgitCompact(LinearLayout row, String title, View.OnClickListener click) {
        Button b = compactButton(title);
        b.setTextColor(0xFF493B00);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFFFE8A3));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(42), 1);
        p.setMargins(dp(2), dp(3), dp(2), dp(1));
        row.addView(b, p); b.setOnClickListener(click);
    }
    private void setCardInfo(TextView target, String message) {
        if (target != null) target.setText(message);
        if (target == autoWorkInfo && pinnedAutoWorkInfo != null) pinnedAutoWorkInfo.setText(message);
        if (target == newProjectInfo && pinnedNewProjectInfo != null) pinnedNewProjectInfo.setText(message);
    }
    private void animateStatusLamp(TextView lamp, int color, boolean blink) {
        if (lamp == null) return;
        Object pendingStop = lamp.getTag();
        if (pendingStop instanceof Runnable) lamp.removeCallbacks((Runnable) pendingStop);
        lamp.setTag(null);
        lamp.clearAnimation();
        lamp.setAlpha(1f);
        lamp.setTextColor(color);
        if (blink) {
            android.view.animation.AlphaAnimation a =
                    new android.view.animation.AlphaAnimation(1f, 0.12f);
            a.setDuration(450);
            a.setRepeatMode(android.view.animation.Animation.REVERSE);
            a.setRepeatCount(android.view.animation.Animation.INFINITE);
            lamp.startAnimation(a);
            final Runnable[] stopBlinkReferenceHolder = new Runnable[1];
            Runnable stopBlink = () -> {
                if (lamp.getTag() == stopBlinkReferenceHolder[0]) {
                    lamp.clearAnimation();
                    lamp.setAlpha(1f);
                    lamp.setTextColor(color);
                    lamp.setTag(null);
                }
            };
            stopBlinkReferenceHolder[0] = stopBlink;
            lamp.setTag(stopBlink);
            lamp.postDelayed(stopBlink, 4000);
        }
    }
    private void setCardLamp(TextView lamp, int color, boolean blink) {
        animateStatusLamp(lamp, color, blink);
        if (lamp == autoWorkLamp) animateStatusLamp(pinnedAutoWorkLamp, color, blink);
        if (lamp == newProjectLamp) animateStatusLamp(pinnedNewProjectLamp, color, blink);
    }
    private String decoratedState(String message, int color) {
        if (color == 0xFFB42318 || color == 0xFFFF0000) return "🔴 ⊗ Failure: " + message;
        if (color == 0xFF16803C || color == 0xFF008000) return "🟢 ● Success: " + message;
        return message;
    }
    private void setAutoState(String message, int color, boolean blink) {
        setCardInfo(autoWorkInfo, decoratedState(message, color));
        if (autoWorkInfo != null) autoWorkInfo.setTextColor(color);
        if (pinnedAutoWorkInfo != null) pinnedAutoWorkInfo.setTextColor(color);
        setCardLamp(autoWorkLamp, color, blink);
    }
    private void setNewProjectState(String message, int color, boolean blink) {
        setCardInfo(newProjectInfo, decoratedState(message, color));
        if (newProjectInfo != null) newProjectInfo.setTextColor(color);
        if (pinnedNewProjectInfo != null) pinnedNewProjectInfo.setTextColor(color);
        setCardLamp(newProjectLamp, color, blink);
    }
    private String buildDeleteConfirmation(List<String> targets) {
        StringBuilder b = new StringBuilder("DELETE ").append(targets.size());
        for (String name : targets) b.append("\n").append(name);
        return b.toString();
    }
    private void showEditorFullView(LinearLayout editorFrame) {
        if (editorFrame == null || editorFrame.getParent() == null) return;
        final android.view.ViewGroup originalParent = (android.view.ViewGroup) editorFrame.getParent();
        final int originalIndex = originalParent.indexOfChild(editorFrame);
        final android.view.ViewGroup.LayoutParams originalFrameParams = editorFrame.getLayoutParams();
        final android.view.ViewGroup.LayoutParams originalEditorParams = editorInput.getLayoutParams();

        originalParent.removeView(editorFrame);

        LinearLayout fullRoot = new LinearLayout(this);
        fullRoot.setOrientation(LinearLayout.VERTICAL);
        fullRoot.setBackgroundColor(0xFFF2F3F5);
        fullRoot.setPadding(dp(6), dp(6), dp(6), dp(6));

        TextView hint = new TextView(this);
        hint.setText("Full View  •  Press the device Back button to return");
        hint.setTextSize(13);
        hint.setTextColor(0xFF26364D);
        hint.setPadding(dp(8), dp(8), dp(8), dp(8));
        fullRoot.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        editorInput.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
        editorInput.setFocusableInTouchMode(true);
        editorInput.setCursorVisible(true);
        editorInput.setEnabled(true);
        editorInput.setVerticalScrollBarEnabled(true);
        editorInput.setHorizontalScrollBarEnabled(true);
        editorInput.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        fullRoot.addView(editorFrame, new LinearLayout.LayoutParams(-1, 0, 1));

        final android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.setContentView(fullRoot);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> {
            if (editorFrame.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) editorFrame.getParent()).removeView(editorFrame);
            }
            editorInput.setLayoutParams(originalEditorParams);
            if (editorFrame.getParent() == null) {
                int safeIndex = Math.min(Math.max(0, originalIndex), originalParent.getChildCount());
                originalParent.addView(editorFrame, safeIndex, originalFrameParams);
            }
            updateLineNumbers();
        });
        dialog.show();
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(-1, -1);
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        editorInput.requestFocus();
        editorInput.post(() -> {
            editorInput.setSelection(editorInput.getText().length());
            editorInput.requestFocus();
        });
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

    private void chooseAawpSourceFolder() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick, PICK_AAWP_SOURCE_FOLDER);
        setAutoState("Choose any source folder. ATG will only read files explicitly requested by the loaded AAWP package.", 0xFF1769D2, true);
    }
    private void restoreAawpSourceFolder() {
        android.content.SharedPreferences prefs = getSharedPreferences("atg_aawp_source", MODE_PRIVATE);
        aawpSourceFolderUri = prefs.getString("tree_uri", "");
        if (!aawpSourceFolderUri.isEmpty()) {
            try {
                Uri uri = Uri.parse(aawpSourceFolderUri);
                aawpSourceFolder = DocumentFile.fromTreeUri(this, uri);
                if (aawpSourceFolder == null || !aawpSourceFolder.canRead()) throw new IOException("Saved folder is no longer accessible.");
                updateAawpSourceLabel();
            } catch (Exception e) {
                aawpSourceFolder = null;
                aawpSourceFolderUri = "";
                getSharedPreferences("atg_aawp_source", MODE_PRIVATE).edit().remove("tree_uri").apply();
                updateAawpSourceLabel();
            }
        } else updateAawpSourceLabel();
    }
    private void updateAawpSourceLabel() {
        if (aawpSourceLabel == null) return;
        String name = aawpSourceFolder == null ? "not selected" : String.valueOf(aawpSourceFolder.getName());
        aawpSourceLabel.setText("Source folder: " + name);
    }
    private String aawpSourcePath(JSONObject item) {
        String path = item.optString("source", "").trim();
        if (path.isEmpty()) path = item.optString("sourcePath", "").trim();
        return path;
    }
    private void collectAawpSourcePaths(JSONArray operations, LinkedHashSet<String> paths) throws Exception {
        for (int i = 0; i < operations.length(); i++) {
            JSONObject op = operations.getJSONObject(i);
            String action = op.optString("action", "").trim().toUpperCase(Locale.ROOT);
            if (action.equals("ADD") || action.equals("REPLACE") || action.equals("EDIT")) {
                String source = aawpSourcePath(op);
                if (!source.isEmpty()) paths.add(source);
            } else if (action.equals("ADD FEATURE")) {
                JSONArray files = op.optJSONArray("files");
                if (files != null) for (int f = 0; f < files.length(); f++) {
                    String source = aawpSourcePath(files.getJSONObject(f));
                    if (!source.isEmpty()) paths.add(source);
                }
            }
        }
    }
    private void showAawpRequirements() {
        if (loadedAawpPackage == null) {
            setAutoState("Load an AAWP JSON package first. Then this window will list exactly what it requests.", 0xFFB42318, true);
            return;
        }
        try {
            JSONArray ops = loadedAawpPackage.getJSONArray("operations");
            LinkedHashSet<String> sourcePaths = new LinkedHashSet<>();
            collectAawpSourcePaths(ops, sourcePaths);
            StringBuilder report = new StringBuilder();
            report.append("Package: ").append(loadedAawpName).append("\n")
                    .append("Repository: ").append(loadedAawpPackage.optString("repository", "use current ATG repository"))
                    .append("\nBranch: ").append(loadedAawpPackage.optString("branch", "use current branch"))
                    .append("\nOperations: ").append(ops.length()).append("\n\n");
            report.append("SOURCE FILES REQUESTED\n");
            if (aawpSourceFolder == null) report.append("Source folder: NOT SELECTED\n");
            else report.append("Source folder: ").append(aawpSourceFolder.getName()).append("\n");
            int missingSources = 0;
            if (sourcePaths.isEmpty()) report.append("None. This package contains its file text inside the JSON (or has no file-content operations).\n");
            else {
                for (String source : sourcePaths) {
                    boolean exists = findAawpSourceFile(source) != null;
                    if (!exists) missingSources++;
                    report.append(exists ? "[FOUND] " : "[MISSING] ").append(source).append("\n");
                }
            }
            report.append("\nOPERATIONS\n");
            for (int i = 0; i < ops.length(); i++) {
                JSONObject op = ops.getJSONObject(i);
                String action = op.optString("action", "").toUpperCase(Locale.ROOT);
                report.append(i + 1).append(". ").append(action);
                if (op.has("path")) report.append(" — ").append(op.optString("path"));
                if (op.has("from") || op.has("to")) report.append(" — ").append(op.optString("from")).append(" → ").append(op.optString("to"));
                report.append("\n");
                if (action.equals("ADD FEATURE")) {
                    JSONArray featureFiles = op.optJSONArray("files");
                    if (featureFiles != null) for (int f = 0; f < featureFiles.length(); f++) {
                        JSONObject feature = featureFiles.getJSONObject(f);
                        report.append("   • ").append(feature.optString("action", "ADD"))
                                .append(" ").append(feature.optString("path"));
                        String source = aawpSourcePath(feature);
                        if (!source.isEmpty()) report.append("  ← ").append(source);
                        report.append("\n");
                    }
                } else {
                    String source = aawpSourcePath(op);
                    if (!source.isEmpty()) report.append("   Source file: ").append(source).append("\n");
                }
            }
            report.append("\nOnly the listed source paths will be read from the selected folder. Other files are not uploaded automatically.");
            new AlertDialog.Builder(this).setTitle("AAWP What Do You Need?")
                    .setMessage(report.toString()).setPositiveButton("OK", null).show();
            setAutoState(missingSources == 0 ? "Displayed AAWP requirements. Requested source files are available or embedded in the package."
                    : "Displayed AAWP requirements. " + missingSources + " requested source file(s) are missing; Preview will be blocked until they are supplied.",
                    missingSources == 0 ? 0xFF16803C : 0xFFB42318, true);
        } catch (Exception e) {
            setAutoState("Cannot read AAWP requirements: " + safeMessage(e), 0xFFB42318, true);
        }
    }
    private DocumentFile findAawpSourceFile(String relativePath) {
        if (aawpSourceFolder == null || relativePath == null || !safeRepoPath(relativePath)) return null;
        DocumentFile current = aawpSourceFolder;
        for (String part : relativePath.replace('\\', '/').split("/")) {
            current = current.findFile(part);
            if (current == null) return null;
        }
        return current.isFile() ? current : null;
    }
    private void showAawpSourceFiles() {
        if (aawpSourceFolder == null || !aawpSourceFolder.canRead()) {
            setAutoState("Select a readable Source Folder first.", 0xFFB42318, true);
            return;
        }
        try {
            LinkedHashSet<String> required = new LinkedHashSet<>();
            if (loadedAawpPackage != null) collectAawpSourcePaths(loadedAawpPackage.getJSONArray("operations"), required);
            StringBuilder list = new StringBuilder("Folder: ").append(aawpSourceFolder.getName()).append("\n\n");
            int[] count = new int[]{0};
            appendAawpFolderFiles(aawpSourceFolder, "", required, list, count);
            for (String path : required) if (findAawpSourceFile(path) == null)
                list.append("\n[MISSING REQUIRED] ").append(path);
            if (count[0] == 0) list.append("No readable files found.");
            if (count[0] >= 1000) list.append("\n[List limited to the first 1000 files]");
            new AlertDialog.Builder(this).setTitle("Source Folder Files (" + count[0] + ")")
                    .setMessage(list.toString()).setPositiveButton("OK", null).show();
            setAutoState("Listed " + count[0] + " source file(s). Required files are marked in the list.", 0xFF16803C, true);
        } catch (Exception e) {
            setAutoState("Cannot list source folder: " + safeMessage(e), 0xFFB42318, true);
        }
    }
    private void appendAawpFolderFiles(DocumentFile dir, String prefix, Set<String> required, StringBuilder out, int[] count) {
        if (count[0] >= 1000) return;
        DocumentFile[] children = dir.listFiles();
        if (children == null) return;
        Arrays.sort(children, (a, b) -> String.valueOf(a.getName()).compareToIgnoreCase(String.valueOf(b.getName())));
        for (DocumentFile child : children) {
            if (count[0] >= 1000) break;
            String name = child.getName() == null ? "unnamed" : child.getName();
            String path = prefix.isEmpty() ? name : prefix + "/" + name;
            if (child.isDirectory()) appendAawpFolderFiles(child, path, required, out, count);
            else if (child.isFile()) {
                count[0]++;
                out.append(required.contains(path) ? "[REQUIRED] " : "[AVAILABLE] ")
                        .append(path).append("  (").append(readableSize(child.length())).append(")\n");
            }
        }
    }
    private String readAawpSourceText(String relativePath) throws Exception {
        if (!safeRepoPath(relativePath)) throw new IOException("Unsafe source path: " + relativePath);
        if (aawpSourceFolder == null || !aawpSourceFolder.canRead()) throw new IOException("Select the AAWP Source Folder first.");
        DocumentFile file = findAawpSourceFile(relativePath);
        if (file == null) throw new FileNotFoundException("Required source file is missing: " + relativePath);
        if (file.length() > 15L * 1024L * 1024L) throw new IOException("Source file exceeds 15 MB: " + relativePath);
        try (InputStream in = getContentResolver().openInputStream(file.getUri()); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("Cannot open source file: " + relativePath);
            byte[] buffer = new byte[8192]; int n;
            while ((n = in.read(buffer)) != -1) {
                if (out.size() + n > 15 * 1024 * 1024) throw new IOException("Source file exceeds 15 MB: " + relativePath);
                out.write(buffer, 0, n);
            }
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(out.toByteArray())).toString();
        }
    }
    private JSONObject prepareAawpSources(JSONObject original) throws Exception {
        JSONObject prepared = new JSONObject(original.toString());
        JSONArray ops = prepared.getJSONArray("operations");
        for (int i = 0; i < ops.length(); i++) {
            JSONObject op = ops.getJSONObject(i);
            String action = op.optString("action", "").trim().toUpperCase(Locale.ROOT);
            if (action.equals("ADD") || action.equals("REPLACE") || action.equals("EDIT")) {
                String source = aawpSourcePath(op);
                if (!source.isEmpty()) op.put("content", readAawpSourceText(source));
            } else if (action.equals("ADD FEATURE")) {
                JSONArray files = op.optJSONArray("files");
                if (files != null) for (int f = 0; f < files.length(); f++) {
                    JSONObject file = files.getJSONObject(f);
                    String source = aawpSourcePath(file);
                    if (!source.isEmpty()) file.put("content", readAawpSourceText(source));
                }
            }
        }
        return prepared;
    }

    private void showReplaceSourceDialog(String targetPath) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(6), dp(14), 0);
        TextView targetLabel = label("Target: " + targetPath);
        targetLabel.setTypeface(null, Typeface.BOLD);
        box.addView(targetLabel);
        EditText replacement = multiline("Replacement file content");
        replacement.setMinLines(7);
        LinearLayout sourceButtons = new LinearLayout(this);
        sourceButtons.setOrientation(LinearLayout.HORIZONTAL);
        Button load = button("Load Source");
        Button clear = button("Clear");
        sourceButtons.addView(load, new LinearLayout.LayoutParams(0, dp(42), 1));
        LinearLayout.LayoutParams clearP = new LinearLayout.LayoutParams(0, dp(42), 1);
        clearP.leftMargin = dp(6);
        sourceButtons.addView(clear, clearP);
        box.addView(sourceButtons);
        box.addView(replacement);
        load.setOnClickListener(v -> showSourcePicker(replacement));
        clear.setOnClickListener(v -> replacement.setText(""));
        new AlertDialog.Builder(this).setTitle("Replace GitHub file")
                .setView(box).setNegativeButton("Cancel", null)
                .setPositiveButton("Replace", (d,w) -> {
                    final GitHubApi client;
                    try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
                    final String content = replacement.getText().toString();
                    status("Replacing " + targetPath + "...");
                    worker.execute(() -> {
                        try {
                            JSONObject existing = client.getFile(targetPath);
                            String sha = existing.optString("sha", "");
                            String result = client.putFile(targetPath, content, sha,
                                    "Replace " + targetPath + " with ATG");
                            runOnUiThread(() -> {
                                openedRemotePath = targetPath;
                                remotePathInput.setText(targetPath);
                                editorInput.setText(content);
                                status(result + " " + targetPath);
                                loadRemoteFiles();
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> status("Replace failed: " + safeMessage(e)));
                        }
                    });
                }).show();
    }

    private void createRemoteFileDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(6), dp(18), 0);
        EditText path = compactEdit("Repository path, e.g. app/src/Example.txt");
        EditText content = multiline("New file content");
        content.setMinLines(5);
        LinearLayout sourceRow = new LinearLayout(this);
        sourceRow.setOrientation(LinearLayout.HORIZONTAL);
        Button loadSource = button("Load");
        Button clearSource = button("Clear");
        sourceRow.addView(loadSource, new LinearLayout.LayoutParams(0, dp(42), 1));
        LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(0, dp(42), 1);
        clearParams.leftMargin = dp(6);
        sourceRow.addView(clearSource, clearParams);
        box.addView(path); box.addView(sourceRow); box.addView(content);
        loadSource.setOnClickListener(v -> showSourcePicker(content));
        clearSource.setOnClickListener(v -> content.setText(""));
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
    private void showSourcePicker(EditText target) {
        final String[] options = {"Device storage", "Google Drive", "GitHub repository"};
        new AlertDialog.Builder(this).setTitle("Load file content from")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) launchTextDocumentPicker("Choose a file from device storage", target);
                    else if (which == 1) launchTextDocumentPicker("Choose a file from Google Drive", target);
                    else {
                        EditText remote = compactEdit("Repository file path, e.g. app/src/MainActivity.java");
                        new AlertDialog.Builder(this).setTitle("Load from GitHub repository")
                                .setView(remote).setNegativeButton("Cancel", null)
                                .setPositiveButton("Load", (d,w) -> loadTextFromGitHub(remote.getText().toString().trim(), target))
                                .show();
                    }
                }).show();
    }

    private void launchTextDocumentPicker(String title, EditText target) {
        pendingSourceContent = target;
        pendingSourceLabel = title;
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("*/*");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(Intent.createChooser(pick, title), PICK_SOURCE_TEXT); }
        catch (Exception e) { status("File picker could not be opened: " + safeMessage(e)); }
    }

    private void loadTextFromGitHub(String path, EditText target) {
        if (!safeRepoPath(path)) { status("Enter a valid GitHub repository file path."); return; }
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        status("Loading " + path + " from GitHub...");
        worker.execute(() -> {
            try {
                JSONObject file = client.getFile(path);
                String encoded = file.optString("content", "").replaceAll("\\s", "");
                String text = new String(android.util.Base64.decode(encoded, android.util.Base64.DEFAULT), StandardCharsets.UTF_8);
                runOnUiThread(() -> { target.setText(text); status("Loaded " + path + " from GitHub."); });
            } catch (Exception e) { runOnUiThread(() -> status("GitHub source load failed: " + safeMessage(e))); }
        });
    }

    private void chooseRepositoryFilesToUpload() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("*/*");
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(Intent.createChooser(pick, "Choose complete file(s) to add to GitHub"), PICK_REPOSITORY_UPLOAD); }
        catch (Exception e) { status("File picker could not be opened: " + safeMessage(e)); }
    }

    private void chooseRepositoryProjectFolder() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(Intent.createChooser(pick, "Select the complete Android project folder"), PICK_REPOSITORY_PROJECT_FOLDER); }
        catch (Exception e) { status("Project folder picker could not be opened: " + safeMessage(e)); }
    }

    private void inspectAndConfirmProjectFolder(DocumentFile projectRoot) {
        if (projectRoot == null || !projectRoot.isDirectory() || !projectRoot.canRead()) {
            status("The selected project folder cannot be read.");
            return;
        }
        status("Reading the complete project folder and its nested files...");
        worker.execute(() -> {
            try {
                ArrayList<FileEntry> collected = new ArrayList<>();
                collectProjectFolderFiles(projectRoot, "", collected, new HashSet<String>());
                if (collected.isEmpty()) throw new IOException("No files were found in the selected project folder.");
                runOnUiThread(() -> confirmProjectFolderUpload(projectRoot.getName(), collected));
            } catch (Exception e) {
                runOnUiThread(() -> status("Could not read project folder: " + safeMessage(e)));
            }
        });
    }

    private void collectProjectFolderFiles(DocumentFile folder, String relative, ArrayList<FileEntry> output,
                                           HashSet<String> seenPaths) throws Exception {
        DocumentFile[] children = folder.listFiles();
        if (children == null) throw new IOException("Cannot list folder: " + folder.getName());
        for (DocumentFile child : children) {
            String name = child.getName();
            if (name == null || name.trim().isEmpty() || name.equals(".") || name.equals("..")) continue;
            // A nested .git directory is local Git metadata, not project source to upload to GitHub.
            if (".git".equalsIgnoreCase(name)) continue;
            String path = relative.isEmpty() ? name : relative + "/" + name;
            if (child.isDirectory()) {
                collectProjectFolderFiles(child, path, output, seenPaths);
            } else if (child.isFile()) {
                if (!safeRepoPath(path)) throw new IOException("Unsafe source path: " + path);
                if (!seenPaths.add(path)) throw new IOException("Duplicate project file path: " + path);
                output.add(new FileEntry(child, path));
            }
        }
    }

    private void confirmProjectFolderUpload(String projectName, ArrayList<FileEntry> projectFiles) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(6), dp(18), 0);
        TextView info = label("Selected project: " + projectName + "\nFiles found: " + projectFiles.size()
                + "\nAll nested folder paths and files will be preserved. The selected folder's contents will be placed under the destination path below. The local .git metadata folder is excluded. GitHub creates parent folders automatically when files are committed.");
        info.setTextSize(12);
        EditText destination = compactEdit("Destination folder in GitHub (leave empty for repository root)");
        EditText commit = compactEdit("Commit message");
        commit.setText("Load complete project folder: " + projectName);
        box.addView(info);
        box.addView(destination);
        box.addView(commit);
        new AlertDialog.Builder(this).setTitle("Load Project Folder into GitHub")
                .setView(box).setNegativeButton("Cancel", null)
                .setPositiveButton("Upload Complete Project + Commit", (dialog, which) -> {
                    String prefix = destination.getText().toString().trim().replace('\\', '/');
                    while (prefix.startsWith("/")) prefix = prefix.substring(1);
                    while (prefix.endsWith("/")) prefix = prefix.substring(0, prefix.length() - 1);
                    if (!prefix.isEmpty() && !safeRepoPath(prefix)) { status("Invalid destination path. Use a relative path without . or .. segments."); return; }
                    String message = commit.getText().toString().trim();
                    if (message.isEmpty()) { status("Enter a commit message."); return; }
                    ArrayList<FileEntry> uploadEntries = new ArrayList<>();
                    HashSet<String> unique = new HashSet<>();
                    for (FileEntry entry : projectFiles) {
                        String target = prefix.isEmpty() ? entry.path : prefix + "/" + entry.path;
                        if (!safeRepoPath(target) || !unique.add(target)) { status("Invalid or duplicate destination: " + target); return; }
                        uploadEntries.add(new FileEntry(entry.file, target));
                    }
                    final GitHubApi client;
                    try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
                    status("Checking GitHub for conflicts before uploading " + uploadEntries.size() + " project files...");
                    worker.execute(() -> {
                        try {
                            ArrayList<String> existingPaths = client.listFiles();
                            HashSet<String> existingFiles = new HashSet<>(existingPaths);
                            HashSet<String> existingDirs = new HashSet<>(client.lastListedDirectories);
                            existingFiles.removeAll(existingDirs);
                            for (FileEntry entry : uploadEntries) {
                                if (existingFiles.contains(entry.path) || existingDirs.contains(entry.path))
                                    throw new IOException("A file or folder already exists at " + entry.path + ". Nothing was uploaded; choose another destination or remove the conflict first.");
                                int slash = entry.path.lastIndexOf('/');
                                while (slash > 0) {
                                    String parent = entry.path.substring(0, slash);
                                    if (existingFiles.contains(parent)) throw new IOException("A repository file blocks the destination path: " + parent);
                                    slash = parent.lastIndexOf('/');
                                }
                            }
                            String result = client.upload(uploadEntries, message);
                            runOnUiThread(() -> { status("Project folder loaded successfully. " + result); loadRemoteFiles(); });
                        } catch (Exception e) { runOnUiThread(() -> status("Project folder upload failed: " + safeMessage(e))); }
                    });
                }).show();
    }

    private String displayNameForUri(Uri uri) {
        String name = "";
        android.database.Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (Exception ignored) { }
        finally { if (cursor != null) cursor.close(); }
        if (name == null || name.trim().isEmpty()) name = uri.getLastPathSegment();
        if (name == null || name.trim().isEmpty()) name = "uploaded-file";
        return name.replace('\\', '_').replace('/', '_').trim();
    }

    private void confirmRepositoryFileUpload(ArrayList<Uri> uris) {
        if (uris == null || uris.isEmpty()) { status("No files were selected."); return; }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(6), dp(18), 0);
        EditText destination = compactEdit("Full destination folder path from repository root, e.g. app/src/main/java/com/example/data");
        EditText commit = compactEdit("Commit message");
        commit.setText("Add files with ATG");
        TextView info = label(uris.size() + " complete file(s) selected. Enter the full folder path from the repository root. ATG will automatically create every missing nested folder in that path, then place each file there using its original filename. You do not need to create the folders first.");
        info.setTextSize(12);
        box.addView(info);
        box.addView(destination);
        box.addView(commit);
        new AlertDialog.Builder(this).setTitle("Add file(s) and automatically create folder path")
                .setView(box).setNegativeButton("Cancel", null)
                .setPositiveButton("Upload + Commit", (d, w) -> {
                    String folder = destination.getText().toString().trim().replace('\\', '/');
                    while (folder.endsWith("/")) folder = folder.substring(0, folder.length() - 1);
                    if (!folder.isEmpty() && !safeRepoPath(folder)) { status("Invalid destination folder path. Enter a relative path from the repository root without a leading slash, . or .. segments."); return; }
                    String message = commit.getText().toString().trim();
                    if (message.isEmpty()) { status("Enter a commit message."); return; }
                    ArrayList<FileEntry> chosen = new ArrayList<>();
                    HashSet<String> uniquePaths = new HashSet<>();
                    for (Uri uri : uris) {
                        String name = displayNameForUri(uri);
                        String target = (folder.isEmpty() ? "" : folder + "/") + name;
                        if (!safeRepoPath(target) || !uniquePaths.add(target)) { status("Invalid or duplicate destination file path: " + target); return; }
                        DocumentFile document = DocumentFile.fromSingleUri(this, uri);
                        if (document == null) { status("Cannot access selected file: " + name); return; }
                        chosen.add(new FileEntry(document, target));
                        try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                        catch (Exception ignored) { }
                    }
                    final GitHubApi client;
                    try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
                    status("Checking destination paths and preparing any missing nested folders...");
                    worker.execute(() -> {
                        try {
                            for (FileEntry entry : chosen) {
                                try {
                                    client.getFile(entry.path);
                                    throw new IOException("A repository file already exists at " + entry.path + ". Nothing was uploaded; use Replace if you intend to overwrite it.");
                                } catch (IOException ex) {
                                    if (ex.getMessage() != null && ex.getMessage().contains("already exists")) throw ex;
                                    if (ex.getMessage() == null || !ex.getMessage().contains("404")) throw ex;
                                }
                            }
                            String result = client.upload(chosen, message);
                            runOnUiThread(() -> { status(result); loadRemoteFiles(); });
                        } catch (Exception e) { runOnUiThread(() -> status("File upload failed: " + safeMessage(e))); }
                    });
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
                + "    { \"action\": \"ADD\", \"path\": \"README.md\", \"source\": \"files/README.md\" },\n"
                + "    { \"action\": \"REPLACE\", \"path\": \"file.txt\", \"content\": \"new text\" },\n"
                + "    { \"action\": \"DELETE\", \"path\": \"old.txt\" },\n"
                + "    { \"action\": \"MOVE\", \"from\": \"old.txt\", \"to\": \"new.txt\" },\n"
                + "    { \"action\": \"CREATE FOLDER\", \"path\": \"new-folder\" },\n"
                + "    { \"action\": \"EDIT\", \"path\": \"existing.txt\", \"content\": \"updated\" },\n"
                + "    { \"action\": \"ADD FEATURE\", \"files\": [{\"path\": \"feature.txt\", \"source\": \"feature.txt\"}] },\n"
                + "    { \"action\": \"BUILD\" }\n"
                + "  ]\n}\n\n"
                + "Paths must stay inside the selected repository. For ADD/REPLACE/EDIT, provide either inline content or source (a relative UTF-8 text file path inside the selected Source Folder). "
                + "ADD FEATURE file entries support the same source field. Source paths cannot use .. or absolute paths. "
                + "Only explicitly listed source files are read; other files in the folder are ignored. Each operation is committed separately.";
        new AlertDialog.Builder(this).setTitle("AAWP package format")
                .setMessage("Load a JSON file with this structure:\n\n" + sample)
                .setPositiveButton("OK", null).show();
    }
    private boolean isExecutableProjectFile(String path) {
        if (path == null) return false;
        String name = path.substring(path.lastIndexOf('/') + 1);
        return "gradlew".equalsIgnoreCase(name) || name.toLowerCase(Locale.ROOT).endsWith(".sh");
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
            loadedAawpPackage = prepareAawpSources(loadedAawpPackage);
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
                    throw new IllegalArgumentException("Missing content or source file at item " + (i + 1) + ".");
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
                            throw new IllegalArgumentException("Invalid ADD FEATURE file or missing content/source at item " + (i + 1) + ".");
                    }
                }
                if (action.equals("MOVE") || action.equals("RENAME")) {
                    if (!safeRepoPath(op.optString("from","")) || !safeRepoPath(op.optString("to","")))
                        throw new IllegalArgumentException("Invalid source/destination path at item " + (i + 1) + ".");
                }
                preview.append(i + 1).append(". ").append(action).append("  ")
                    .append(action.equals("MOVE") || action.equals("RENAME") ? op.optString("from") + " -> " + op.optString("to") : path)
                    .append("\n");
                String sourceRef = aawpSourcePath(op);
                if (!sourceRef.isEmpty()) preview.append("   Source: ").append(sourceRef).append("\n");
                if (action.equals("ADD FEATURE")) {
                    JSONArray featureFiles = op.getJSONArray("files");
                    for (int f = 0; f < featureFiles.length(); f++) {
                        JSONObject featureFile = featureFiles.getJSONObject(f);
                        preview.append("   + ").append(featureFile.optString("path"));
                        String featureSource = aawpSourcePath(featureFile);
                        if (!featureSource.isEmpty()) preview.append("  (Source: ").append(featureSource).append(")");
                        preview.append("\n");
                    }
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
                    runOnUiThread(() -> setAutoState("Applying AAWP changes: " + completed + "/" + ops.length() + " completed.", 0xFF1769D2, false));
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
        b.setMinHeight(dp(42)); b.setMinimumHeight(dp(42));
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
        if (requestCode == PICK_AAWP_SOURCE_FOLDER && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            DocumentFile candidate = DocumentFile.fromTreeUri(this, uri);
            try {
                if (candidate == null || !candidate.canRead()) throw new IOException("Selected folder cannot be read.");
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                aawpSourceFolder = candidate;
                aawpSourceFolderUri = uri.toString();
                getSharedPreferences("atg_aawp_source", MODE_PRIVATE).edit().putString("tree_uri", aawpSourceFolderUri).apply();
                updateAawpSourceLabel();
                setAutoState("Source folder selected: " + aawpSourceFolder.getName() + ". The folder choice is saved for future AAWP runs.", 0xFF16803C, true);
            } catch (Exception e) {
                setAutoState("Could not select source folder: " + safeMessage(e), 0xFFB42318, true);
            }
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
                setAutoState("Loaded " + loadedAawpName + ". Tap Need to inspect the requested files and operations. No changes have been made.", 0xFF16803C, true);
            } catch (Exception e) {
                loadedAawpPackage = null;
                setAutoState("Could not load AAWP package: " + safeMessage(e), 0xFFB42318, true);
            }
        }
        if (requestCode == PICK_REPOSITORY_PROJECT_FOLDER && resultCode == RESULT_OK && data != null) {
            Uri treeUri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                DocumentFile projectRoot = DocumentFile.fromTreeUri(this, treeUri);
                importedProjectFolder = projectRoot;
                inspectAndConfirmProjectFolder(projectRoot);
            } catch (Exception e) { status("Could not access selected project folder: " + safeMessage(e)); }
        }
        if (requestCode == PICK_REPOSITORY_UPLOAD && resultCode == RESULT_OK && data != null) {
            ArrayList<Uri> chosenUris = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    Uri uri = data.getClipData().getItemAt(i).getUri();
                    if (uri != null) chosenUris.add(uri);
                }
            } else if (data.getData() != null) chosenUris.add(data.getData());
            confirmRepositoryFileUpload(chosenUris);
        }
        if (requestCode == PICK_SOURCE_TEXT && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            EditText target = pendingSourceContent;
            pendingSourceContent = null;
            if (uri != null && target != null) {
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {}
                worker.execute(() -> {
                    try (InputStream in = getContentResolver().openInputStream(uri);
                         ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                        if (in == null) throw new IOException("Cannot open selected source file.");
                        byte[] buffer = new byte[8192]; int n;
                        while ((n = in.read(buffer)) != -1) {
                            if (out.size() + n > 15 * 1024 * 1024) throw new IOException("Selected source exceeds 15 MB.");
                            out.write(buffer, 0, n);
                        }
                        String text = StandardCharsets.UTF_8.newDecoder()
                                .onMalformedInput(CodingErrorAction.REPORT)
                                .onUnmappableCharacter(CodingErrorAction.REPORT)
                                .decode(ByteBuffer.wrap(out.toByteArray())).toString();
                        runOnUiThread(() -> { target.setText(text); status("Source file loaded into the content editor."); });
                    } catch (Exception e) { runOnUiThread(() -> status("Source file load failed: " + safeMessage(e))); }
                });
            }
            return;
        }
        if (requestCode == CREATE_ARTIFACT_FILE && resultCode == RESULT_OK && data != null) {
            Uri destination = data.getData();
            final String downloadUrl = pendingArtifactUrl;
            final String token = pendingArtifactToken;
            pendingArtifactUrl = ""; pendingArtifactToken = "";
            status("Downloading GitHub Actions build artifact...");
            worker.execute(() -> {
                try {
                    downloadAuthenticatedFile(downloadUrl, token, destination);
                    runOnUiThread(() -> status("Build artifact downloaded successfully. The ZIP contains the workflow output files."));
                } catch (Exception e) { runOnUiThread(() -> status("Artifact download failed: " + safeMessage(e))); }
            });
        }
        if (requestCode == CREATE_OUTPUT_REPORT && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("Cannot create output report file.");
                out.write(pendingOutputSave.getBytes(StandardCharsets.UTF_8));
                status("Output Programs report saved successfully.");
            } catch (Exception e) { status("Output report save failed: " + safeMessage(e)); }
            pendingOutputSave = "";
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
    private void loadMyAccountInfo() {
        final String token = currentToken();
        if (token == null || token.trim().isEmpty()) {
            status("Save a GitHub Personal Access Token first to load account information.");
            return;
        }
        final String[] target = {""};
        try { target[0] = repoInput.getText().toString().trim(); } catch (Exception ignored) {}
        status("Loading GitHub account, repository, project folder and latest build information...");
        worker.execute(() -> {
            StringBuilder report = new StringBuilder();
            try {
                GitHubApi client = new GitHubApi(token.trim(), "", "", "main");
                JSONObject user = client.request("GET", "/user", null);
                report.append("GITHUB ACCOUNT INFORMATION\n")
                    .append("Login: ").append(user.optString("login", "Unavailable")).append("\n")
                    .append("Name: ").append(user.optString("name", "Not set")).append("\n")
                    .append("GitHub ID: ").append(user.optString("id", "")).append("\n")
                    .append("Public email: ").append(user.optString("email", "Not public / unavailable")).append("\n")
                    .append("Company: ").append(user.optString("company", "Not set")).append("\n")
                    .append("Location: ").append(user.optString("location", "Not set")).append("\n")
                    .append("Blog: ").append(user.optString("blog", "Not set")).append("\n")
                    .append("Bio: ").append(user.optString("bio", "Not set")).append("\n")
                    .append("Public repositories: ").append(user.optInt("public_repos", 0)).append("\n")
                    .append("Followers: ").append(user.optInt("followers", 0)).append("\n")
                    .append("Following: ").append(user.optInt("following", 0)).append("\n")
                    .append("Account created: ").append(user.optString("created_at", "")).append("\n")
                    .append("GitHub profile: ").append(user.optString("html_url", "")).append("\n");
                try {
                    JSONArray emails = client.requestArray("GET", "/user/emails");
                    report.append("Verified email addresses (if token scope allows):\n");
                    for (int i=0;i<emails.length();i++) {
                        JSONObject e = emails.optJSONObject(i);
                        if (e != null) report.append(" • ").append(e.optString("email", ""))
                            .append(" | primary=").append(e.optBoolean("primary"))
                            .append(" | verified=").append(e.optBoolean("verified")).append("\n");
                    }
                    if (emails.length() == 0) report.append(" • None returned\n");
                } catch (Exception emailError) {
                    report.append("Private email list: unavailable (token may not include user:email permission).\n");
                }
                DocumentFile activeProjectFolder = selectedFolder != null ? selectedFolder : importedProjectFolder;
                report.append("\nCURRENT ATG PROJECT / REPOSITORY\n")
                    .append("Repository field: ").append(target[0].isEmpty() ? "Not configured" : target[0]).append("\n")
                    .append("Branch: ").append(branchInput == null ? "" : branchInput.getText().toString().trim()).append("\n")
                    .append("App version: ").append(getPackageManager().getPackageInfo(getPackageName(), 0).versionName).append("\n")
                    .append("Imported local project folder: ").append(activeProjectFolder == null ? "Not selected" : activeProjectFolder.getName()).append("\n");
                if (activeProjectFolder != null) {
                    DocumentFile gitDir = activeProjectFolder.findFile(".git");
                    report.append("Local .git directory: ").append(gitDir != null && gitDir.isDirectory() ? "Found" : "Not found / not accessible").append("\n");
                    if (gitDir != null && gitDir.isDirectory()) {
                        DocumentFile config = gitDir.findFile("config");
                        if (config != null && config.isFile()) {
                            String cfg = readDocumentText(config, 256 * 1024);
                            report.append(".git/config remotes (credentials hidden):\n");
                            for (String line : cfg.split("\\r?\\n")) if (line.trim().startsWith("url =")) {
                                String remote = line.substring(line.indexOf('=') + 1).trim();
                                remote = remote.replaceAll("(https?://)[^/@]+@", "$1");
                                report.append(" remote = ").append(remote).append("\n");
                            }
                        }
                        DocumentFile head = gitDir.findFile("HEAD");
                        if (head != null && head.isFile()) report.append(".git/HEAD: ").append(readDocumentText(head, 4096).trim()).append("\n");
                    }
                }
                if (!target[0].isEmpty() && target[0].contains("/")) {
                    String[] parts = target[0].split("/", 2);
                    GitHubApi repoClient = new GitHubApi(token.trim(), parts[0], parts[1], branchInput == null ? "main" : branchInput.getText().toString().trim());
                    try {
                        JSONArray commits = repoClient.requestArray("GET", "/repos/" + parts[0] + "/" + parts[1] + "/commits?per_page=1");
                        if (commits.length() > 0) {
                            JSONObject commit = commits.getJSONObject(0);
                            JSONObject commitMeta = commit.optJSONObject("commit");
                            report.append("Latest commit: ").append(commit.optString("sha", "")).append("\n")
                                .append("Commit message: ").append(commitMeta == null ? "" : commitMeta.optString("message", "")).append("\n");
                        }
                    } catch (Exception ignored) { report.append("Latest commit: unavailable for configured repository/permissions.\n"); }
                    try {
                        JSONObject run = repoClient.latestAndroidWorkflowRun();
                        if (run != null) {
                            report.append("Latest build: ").append(run.optString("name", "Workflow")).append(" | ")
                                .append(run.optString("status", "unknown")).append(" / ").append(run.optString("conclusion", "in progress")).append("\n")
                                .append("Run ID: ").append(run.optLong("id")).append("\n")
                                .append("Build URL: ").append(run.optString("html_url", "")).append("\n");
                        }
                    } catch (Exception ignored) { report.append("Latest build: unavailable.\n"); }
                }
            } catch (Exception e) { report.append("\nACCOUNT INFO ERROR: ").append(safeMessage(e)); }
            final String result = report.toString();
            runOnUiThread(() -> showCopyableInfoDialog("My Account Info", result));
        });
    }

    private String readDocumentText(DocumentFile file, int maxBytes) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(file.getUri()); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("Cannot read " + file.getName());
            byte[] b = new byte[4096]; int n;
            while ((n = in.read(b)) != -1) { if (out.size() + n > maxBytes) throw new IOException("File too large to inspect: " + file.getName()); out.write(b,0,n); }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private void showCopyableInfoDialog(String title, String content) {
        ScrollView scroll = new ScrollView(this);
        TextView body = label(content);
        body.setTextIsSelectable(true); body.setTypeface(Typeface.MONOSPACE); body.setTextSize(12);
        body.setPadding(dp(10), dp(10), dp(10), dp(10));
        scroll.addView(body);
        new AlertDialog.Builder(this).setTitle(title).setView(scroll)
            .setPositiveButton("Copy All", (d,w) -> {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(title, content));
                status(title + " copied to clipboard.");
            }).setNegativeButton("Close", null).show();
    }

    private void refreshLatestBuildReport() {
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        status("Finding the latest Android Build and retrieving its report...");
        worker.execute(() -> {
            StringBuilder report = new StringBuilder("OUTPUT PROGRAMS — ANDROID BUILD REPORT\n");
            String runUrl = "";
            String outcome = "unknown";
            boolean reportLoaded = false;
            try {
                JSONObject run = client.latestAndroidWorkflowRun();
                if (run == null) throw new IOException("No Android workflow was found. Expected workflow name 'Android Build' or file .github/workflows/android.yml.");
                long runId = run.optLong("id");
                if (runId <= 0) throw new IOException("GitHub returned an invalid Android workflow run ID.");
                runUrl = run.optString("html_url", "");
                latestBuildUrl = runUrl;
                outcome = run.optString("conclusion", "");
                String runStatus = run.optString("status", "unknown");
                report.append("WORKFLOW IDENTIFICATION\n")
                    .append("Workflow: ").append(run.optString("name", "Android Build")).append("\n")
                    .append("Status: ").append(runStatus).append("\n")
                    .append("Conclusion: ").append(outcome.isEmpty() ? "not completed yet" : outcome).append("\n")
                    .append("Branch: ").append(run.optString("head_branch", "")).append("\n")
                    .append("Commit: ").append(run.optString("head_sha", "")).append("\n")
                    .append("Event: ").append(run.optString("event", "")).append("\n")
                    .append("Started: ").append(run.optString("created_at", "")).append("\n")
                    .append("Updated: ").append(run.optString("updated_at", "")).append("\n")
                    .append("Run ID: ").append(runId).append("\n")
                    .append("Build page: ").append(runUrl).append("\n\n");

                try {
                    JSONObject jobsResult = client.request("GET", "/repos/" + client.owner + "/" + client.repository + "/actions/runs/" + runId + "/jobs?per_page=100", null);
                    JSONArray jobs = jobsResult.optJSONArray("jobs");
                    report.append("JOBS AND STEPS\n");
                    if (jobs == null || jobs.length() == 0) report.append("No job details were returned yet.\n");
                    else for (int i=0;i<jobs.length();i++) {
                        JSONObject job = jobs.getJSONObject(i);
                        report.append("Job: ").append(job.optString("name", ""))
                            .append(" | status: ").append(job.optString("status", "unknown"))
                            .append(" | result: ").append(job.optString("conclusion", "pending")).append("\n");
                        JSONArray steps = job.optJSONArray("steps");
                        if (steps != null) for (int j=0;j<steps.length();j++) {
                            JSONObject step = steps.getJSONObject(j);
                            String conclusion = step.optString("conclusion", "");
                            report.append("  Step: ").append(step.optString("name", ""))
                                .append(" | ").append(step.optString("status", "unknown"))
                                .append(" | ").append(conclusion.isEmpty() ? "pending" : conclusion).append("\n");
                        }
                    }
                } catch (Exception jobError) {
                    report.append("JOB DETAILS ERROR: ").append(safeMessage(jobError)).append("\n");
                }

                try {
                    JSONObject artifacts = client.request("GET", "/repos/" + client.owner + "/" + client.repository + "/actions/runs/" + runId + "/artifacts", null);
                    JSONArray items = artifacts.optJSONArray("artifacts");
                    report.append("\nBUILD OUTPUT ARTIFACTS\n");
                    if (items == null || items.length() == 0) report.append("No downloadable artifacts were attached to this run.\n");
                    else for (int i=0;i<items.length();i++) {
                        JSONObject a = items.getJSONObject(i);
                        report.append(" • ").append(a.optString("name", "artifact"))
                            .append(" | size: ").append(a.optLong("size_in_bytes"))
                            .append(" bytes | expired: ").append(a.optBoolean("expired"))
                            .append(" | archive: ").append(a.optString("archive_download_url", "")).append("\n");
                    }
                } catch (Exception artifactError) {
                    report.append("ARTIFACT LIST ERROR: ").append(safeMessage(artifactError)).append("\n");
                }

                try {
                    String logs = client.downloadRunLogsText(runId);
                    if (logs.trim().isEmpty()) {
                        report.append("\nRAW BUILD LOGS\nGitHub returned an empty log archive. The run may still be in progress or logs may not yet be available.\n");
                    } else {
                        report.append("\nBUILD ERROR SUMMARY\n").append(summarizeBuildErrors(logs));
                        report.append("\nFULL BUILD LOGS (up to 1.5 MB)\n").append(logs).append("\n");
                    }
                } catch (Exception logError) {
                    report.append("\nRAW BUILD LOG RETRIEVAL ERROR: ").append(safeMessage(logError)).append("\n")
                        .append("Check token permissions: the fine-grained GitHub token needs Actions: Read access for this repository. For classic tokens, use the appropriate repo access. HTTP 403/404 can also mean the token cannot read Actions or the repository.\n");
                }

                report.append("\nBUILD VS APP RUNTIME\n")
                    .append("This report diagnoses GitHub Actions build/compile failures. A crash after installing and opening the APK is a separate Android runtime issue and is not recorded in the GitHub build log. For that issue, collect Android Logcat or a crash report separately.\n")
                    .append("\nREPORT SAVE/COPY\nUse Copy Report or Save Report File to preserve this report. Save Report File writes the full text currently shown in this box.\n");
                reportLoaded = true;
            } catch (Exception e) {
                report.append("BUILD REPORT ERROR: ").append(safeMessage(e)).append("\n")
                    .append("Permission check: confirm the token belongs to an account with repository access and has Actions: Read permission for this repository. Also verify the owner/repository field.\n");
            }

            final String text = report.toString();
            final String url = runUrl;
            final boolean loaded = reportLoaded;
            final String finalOutcome = outcome;
            runOnUiThread(() -> {
                if (outputReportInput == null) {
                    status("Build report was retrieved but the Output Programs field is unavailable.");
                    return;
                }
                String existing = outputReportInput.getText().toString().trim();
                outputReportInput.setText(text + (existing.isEmpty() ? "" : "\n\nPREVIOUS REPORT / USER NOTES\n" + existing));
                latestBuildUrl = url;
                if (!loaded) {
                    status("Build report retrieval FAILED. Read BUILD REPORT ERROR in Output Programs.");
                } else if ("failure".equalsIgnoreCase(finalOutcome)) {
                    status("Android Build completed with FAILURE. Build errors and logs are shown in Output Programs.");
                } else if ("success".equalsIgnoreCase(finalOutcome)) {
                    status("Android Build succeeded. Full available build logs are shown in Output Programs.");
                } else {
                    status("Android Build report loaded. Workflow status: " + (finalOutcome.isEmpty() ? "in progress" : finalOutcome) + ".");
                }
            });
        });
    }

    private String summarizeBuildErrors(String logs) {
        StringBuilder summary = new StringBuilder();
        String[] lines = logs.split("\\r?\\n");
        int matches = 0;
        for (int i=0;i<lines.length;i++) {
            String line = lines[i];
            String lower = line.toLowerCase(Locale.ROOT);
            boolean relevant = lower.contains(" error:")
                || lower.contains(": error ")
                || lower.contains(" e: ")
                || lower.startsWith("e: ")
                || lower.contains("what went wrong:")
                || lower.contains("execution failed for task")
                || lower.contains("compilation failed")
                || lower.contains("could not resolve")
                || lower.contains("could not find")
                || lower.contains("failed to")
                || lower.contains("exception:")
                || lower.contains("cannot find symbol")
                || lower.contains("unresolved reference")
                || lower.contains("manifest merger failed")
                || lower.contains("duplicate class")
                || lower.contains("build failed");
            if (relevant) {
                summary.append("Line ").append(i + 1).append(": ").append(line).append("\n");
                matches++;
                if (matches >= 250) {
                    summary.append("Error summary capped at 250 matching lines; consult FULL BUILD LOGS below.\n");
                    break;
                }
            }
        }
        if (matches == 0) summary.append("No common Gradle/Java/Kotlin error markers were detected in the downloaded logs. Review FULL BUILD LOGS below; the workflow may still be running or the failure may use different wording.\n");
        return summary.toString();
    }

    private void openLatestBuildOutput() {
        String url = latestBuildUrl;
        if (url.isEmpty()) {
            try {
                String[] parts = repoParts();
                url = "https://github.com/" + parts[0] + "/" + parts[1] + "/actions";
            } catch (Exception e) { status("Configure owner/repository first, or refresh Latest Build."); return; }
        }
        openWebPage(url, "GitHub Actions opened. Select the workflow run, then download its available APK/build artifacts.");
    }

    private void chooseLatestArtifactDownload() {
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        status("Checking the latest build for downloadable output artifacts...");
        worker.execute(() -> {
            try {
                JSONObject latestRun = client.latestAndroidWorkflowRun();
                if (latestRun == null) throw new IOException("No Android Build workflow run exists yet.");
                long runId = latestRun.optLong("id");
                if (runId <= 0) throw new IOException("GitHub returned an invalid Android Build run ID.");
                JSONObject artifactResult = client.request("GET", "/repos/" + client.owner + "/" + client.repository + "/actions/runs/" + runId + "/artifacts", null);
                JSONArray artifacts = artifactResult.optJSONArray("artifacts");
                if (artifacts == null || artifacts.length() == 0) throw new IOException("The latest build has no uploaded artifacts. Check whether the workflow uploaded an APK or other output.");
                ArrayList<JSONObject> available = new ArrayList<>();
                ArrayList<String> labels = new ArrayList<>();
                for (int i=0;i<artifacts.length();i++) {
                    JSONObject a = artifacts.getJSONObject(i);
                    if (a.optBoolean("expired", false)) continue;
                    available.add(a);
                    labels.add(a.optString("name", "artifact") + "  •  " + a.optLong("size_in_bytes") + " bytes");
                }
                if (available.isEmpty()) throw new IOException("All artifacts from the latest build have expired.");
                runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("Choose build output to download")
                    .setItems(labels.toArray(new String[0]), (d, which) -> {
                        JSONObject selected = available.get(which);
                        long artifactId = selected.optLong("id");
                        pendingArtifactUrl = "https://api.github.com/repos/" + client.owner + "/" + client.repository + "/actions/artifacts/" + artifactId + "/zip";
                        pendingArtifactToken = currentToken();
                        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        create.addCategory(Intent.CATEGORY_OPENABLE); create.setType("application/zip");
                        create.putExtra(Intent.EXTRA_TITLE, selected.optString("name", "GitHub-Build-Artifact") + ".zip");
                        try { startActivityForResult(create, CREATE_ARTIFACT_FILE); }
                        catch (Exception e) { pendingArtifactUrl = ""; pendingArtifactToken = ""; status("Cannot open file save dialog: " + safeMessage(e)); }
                    }).setNegativeButton("Cancel", null).show());
            } catch (Exception e) { runOnUiThread(() -> status("No downloadable build output: " + safeMessage(e))); }
        });
    }

    private void downloadAuthenticatedFile(String initialUrl, String token, Uri destination) throws Exception {
        URL url = new URL(initialUrl);
        for (int redirects = 0; redirects <= 5; redirects++) {
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET"); connection.setConnectTimeout(20000); connection.setReadTimeout(120000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "ATG-Android");
            if ("api.github.com".equalsIgnoreCase(url.getHost())) {
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("Authorization", "Bearer " + token);
                connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            }
            int code = connection.getResponseCode();
            if (code >= 300 && code < 400) {
                String location = connection.getHeaderField("Location"); connection.disconnect();
                if (location == null || location.isEmpty()) throw new IOException("GitHub returned a redirect without a download address.");
                url = new URL(url, location); continue;
            }
            if (code < 200 || code >= 300) {
                String detail = "HTTP " + code;
                InputStream err = connection.getErrorStream();
                if (err != null) try (InputStream in = err; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] b = new byte[2048]; int n; while ((n = in.read(b)) != -1 && out.size() < 8192) out.write(b,0,n);
                    try { detail = new JSONObject(out.toString("UTF-8")).optString("message", detail); } catch (Exception ignored) {}
                }
                connection.disconnect(); throw new IOException("Artifact download failed: " + detail);
            }
            try (InputStream in = connection.getInputStream(); OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                if (out == null) throw new IOException("Cannot write to the selected destination.");
                byte[] buffer = new byte[16384]; int n; long total = 0;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > 600L * 1024L * 1024L) throw new IOException("Artifact exceeds the 600 MB safety limit.");
                    out.write(buffer, 0, n);
                }
                out.flush();
            } finally { connection.disconnect(); }
            return;
        }
        throw new IOException("Too many redirects while downloading the artifact.");
    }

    private void copyOutputReport() {
        String value = outputReportInput == null ? "" : outputReportInput.getText().toString();
        if (value.trim().isEmpty()) { status("There is no output report to copy."); return; }
        android.content.ClipboardManager cm = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("ATG Output Programs", value));
        status("Output Programs report copied to clipboard.");
    }

    private void saveOutputReport() {
        String value = outputReportInput == null ? "" : outputReportInput.getText().toString();
        if (value.trim().isEmpty()) { status("Enter or load a report before saving."); return; }
        pendingOutputSave = value;
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.setType("text/plain");
        create.putExtra(Intent.EXTRA_TITLE, "ATG_Output_Programs_Report.txt");
        try { startActivityForResult(create, CREATE_OUTPUT_REPORT); }
        catch (Exception e) { status("Cannot open save dialog: " + safeMessage(e)); }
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

    private void loadProjectView() {
        if (projectViewList == null) return;
        boolean showCodeControls = projectViewMode == 0;
        if (projectCodeActions != null) projectCodeActions.setVisibility(showCodeControls ? View.VISIBLE : View.GONE);
        if (projectCodeMoveRow != null) projectCodeMoveRow.setVisibility(showCodeControls ? View.VISIBLE : View.GONE);
        if (projectCodeAddRow != null) projectCodeAddRow.setVisibility(showCodeControls ? View.VISIBLE : View.GONE);
        if (!showCodeControls) {
            selectedProjectPaths.clear();
            projectPathChecks.clear();
        }
        final GitHubApi client;
        try { client = api(); }
        catch (Exception e) { projectViewSummary.setText("Project view unavailable: " + safeMessage(e)); return; }
        final int mode = projectViewMode;
        projectViewSummary.setText("Loading latest GitHub " + (mode == 0 ? "Code" : "Actions") + " data for " + client.owner + "/" + client.repository + "...");
        projectViewList.removeAllViews();
        worker.execute(() -> {
            try {
                if (mode == 0) {
                    ArrayList<String> paths = client.listFiles();
                    runOnUiThread(() -> {
                        projectViewSummary.setText("Code • " + client.owner + "/" + client.repository + " • branch " + client.branch + " • " + paths.size() + " files");
                        projectViewList.removeAllViews();
                        selectedProjectPaths.clear();
                        projectPathChecks.clear();
                        if (paths.isEmpty()) projectViewList.addView(label("No files found in this branch."));
                        for (String path : paths) {
                            LinearLayout row = new LinearLayout(this);
                            row.setOrientation(LinearLayout.HORIZONTAL);
                            row.setGravity(Gravity.CENTER_VERTICAL);
                            CheckBox check = new CheckBox(this);
                            check.setChecked(false);
                            check.setOnCheckedChangeListener((button, checked) -> {
                                if (checked) selectedProjectPaths.add(path); else selectedProjectPaths.remove(path);
                            });
                            projectPathChecks.put(path, check);
                            row.addView(check, new LinearLayout.LayoutParams(dp(42), dp(42)));
                            TextView pathText = label("📄  " + path);
                            pathText.setTextSize(12); pathText.setPadding(dp(6), dp(7), dp(6), dp(7));
                            pathText.setOnClickListener(v -> { remotePathInput.setText(path); openRemoteFile(); });
                            row.addView(pathText, new LinearLayout.LayoutParams(0, -2, 1));
                            projectViewList.addView(row);
                        }
                    });
                } else {
                    JSONObject result = client.request("GET", "/repos/" + client.owner + "/" + client.repository + "/actions/runs?per_page=10", null);
                    JSONArray runs = result.optJSONArray("workflow_runs");
                    runOnUiThread(() -> {
                        projectViewList.removeAllViews();
                        int count = runs == null ? 0 : runs.length();
                        String latest = count == 0 ? "No workflow runs found." : "Latest: " + runs.optJSONObject(0).optString("name", "Workflow") + " • " + runs.optJSONObject(0).optString("status") + " / " + runs.optJSONObject(0).optString("conclusion", "running");
                        projectViewSummary.setText("Actions • " + client.owner + "/" + client.repository + " • " + latest);
                        if (count == 0) projectViewList.addView(label("No Actions runs are available for this repository."));
                        for (int i = 0; i < count; i++) {
                            JSONObject run = runs.optJSONObject(i);
                            String name = run.optString("name", "Workflow");
                            String statusText = run.optString("status", "unknown");
                            String conclusion = run.optString("conclusion", "in progress");
                            String branch = run.optString("head_branch", "");
                            String created = run.optString("created_at", "");
                            String url = run.optString("html_url", "");
                            TextView row = label(name + "\n" + statusText + " • " + conclusion + " • " + branch + "\n" + created);
                            row.setTextSize(12); row.setPadding(dp(6), dp(8), dp(6), dp(8));
                            row.setOnClickListener(v -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {} });
                            projectViewList.addView(row);
                        }
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> { projectViewSummary.setText("GitHub data could not be loaded: " + safeMessage(e)); projectViewList.removeAllViews(); });
            }
        });
    }

    private void refreshProjectPathChecks() {
        for (Map.Entry<String, CheckBox> entry : projectPathChecks.entrySet()) {
            CheckBox cb = entry.getValue();
            cb.setOnCheckedChangeListener(null);
            cb.setChecked(selectedProjectPaths.contains(entry.getKey()));
            String path = entry.getKey();
            cb.setOnCheckedChangeListener((button, checked) -> {
                if (checked) selectedProjectPaths.add(path); else selectedProjectPaths.remove(path);
            });
        }
    }

    private void deleteSelectedProjectCodePaths() {
        if (selectedProjectPaths.isEmpty()) { status("Select one or more Code files first."); return; }
        ArrayList<String> targets = new ArrayList<>(selectedProjectPaths);
        Collections.sort(targets, String.CASE_INSENSITIVE_ORDER);
        StringBuilder prompt = new StringBuilder("Permanently delete these GitHub paths?\\n\\n");
        for (String path : targets) prompt.append(path).append("\\n");
        new AlertDialog.Builder(this).setTitle("Delete selected Code files")
                .setMessage(prompt.toString()).setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d,w) -> {
                    final GitHubApi client;
                    try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
                    worker.execute(() -> {
                        try {
                            String result = client.deletePaths(targets, "Delete selected files from ATG Code view");
                            runOnUiThread(() -> { selectedProjectPaths.clear(); status(result); loadProjectView(); });
                        } catch (Exception e) { runOnUiThread(() -> status("Delete failed: " + safeMessage(e))); }
                    });
                }).show();
    }

    private void openProjectFile(String path) {
        worker.execute(() -> {
            try {
                JSONObject file = api().getFile(path);
                String encoded = file.optString("content", "").replace("\n", "").trim();
                String content = new String(android.util.Base64.decode(encoded, android.util.Base64.DEFAULT), StandardCharsets.UTF_8);
                runOnUiThread(() -> {
                    ScrollView scroller = new ScrollView(this);
                    TextView body = label(content);
                    body.setTextIsSelectable(true); body.setTextSize(12); body.setTypeface(Typeface.MONOSPACE);
                    body.setPadding(dp(10), dp(10), dp(10), dp(10));
                    scroller.addView(body);
                    new AlertDialog.Builder(this).setTitle(path).setView(scroller).setPositiveButton("Close", null).show();
                });
            } catch (Exception e) { runOnUiThread(() -> status("Cannot open " + path + ": " + safeMessage(e))); }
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
                if (checked) {
                    selectedRepositories.add(repo.fullName);
                    String[] parts = repo.fullName.split("/", 2);
                    if (parts.length == 2) { repoInput.setText(repo.fullName); branchInput.setText(repo.defaultBranch.isEmpty() ? "main" : repo.defaultBranch); }
                } else selectedRepositories.remove(repo.fullName);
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
                HashSet<String> folders = new HashSet<>(client.lastListedDirectories);
                runOnUiThread(() -> {
                    remotePaths.clear(); remotePaths.addAll(paths);
                    remoteDirectoryPaths.clear(); remoteDirectoryPaths.addAll(folders);
                    selectedRemotePaths.clear();
                    showRemotePaths(paths);
                    remoteFileLabel.setText(paths.size() + " path(s) in repository (files and folders).");
                    status("Repository file list loaded.");
                });
            } catch (Exception e) { runOnUiThread(() -> status("Load failed: " + safeMessage(e))); }
        });
    }
    private void showRemotePaths(List<String> paths) {
        remoteList.removeAllViews();
        remotePathChecks.clear();
        displayedRemotePaths.clear();
        displayedRemotePaths.addAll(paths);
        for (String path : paths) {
            boolean isFolder = remoteDirectoryPaths.contains(path);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox check = new CheckBox(this);
            check.setText("");
            check.setPadding(0, 0, 0, 0);
            check.setChecked(selectedRemotePaths.contains(path));
            check.setOnCheckedChangeListener((button, checked) -> {
                if (checked) selectedRemotePaths.add(path);
                else selectedRemotePaths.remove(path);
            });
            remotePathChecks.put(path, check);
            row.addView(check, new LinearLayout.LayoutParams(dp(42), dp(42)));
            TextView pathLabel = label((isFolder ? "📁  " : "📄  ") + path);
            pathLabel.setTextSize(12);
            pathLabel.setTextColor(0xFF202938);
            pathLabel.setPadding(dp(5), dp(8), dp(5), dp(8));
            pathLabel.setOnClickListener(v -> {
                if (isFolder) {
                    remotePathInput.setText(path);
                    status("Folder selected: " + path + ". Use its checkbox and Delete to remove it.");
                } else {
                    remotePathInput.setText(path);
                    openRemoteFile();
                }
            });
            row.addView(pathLabel, new LinearLayout.LayoutParams(0, -2, 1));
            remoteList.addView(row);
        }
    }

    private void filterLoadedRemotePaths() {
        if (remoteQuickSearchInput == null) return;
        String query = remoteQuickSearchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (remotePaths.isEmpty()) {
            status("Load the GitHub repository file list first.");
            return;
        }
        if (query.isEmpty()) {
            showRemotePaths(remotePaths);
            remoteFileLabel.setText(remotePaths.size() + " path(s) in repository (files and folders).");
            status("Showing all loaded repository paths.");
            return;
        }
        ArrayList<String> matches = new ArrayList<>();
        for (String path : remotePaths) {
            if (path.toLowerCase(Locale.ROOT).contains(query)) matches.add(path);
        }
        showRemotePaths(matches);
        remoteFileLabel.setText(matches.size() + " matching path(s) out of " + remotePaths.size() + " loaded repository paths.");
        status("Repository path search completed.");
    }

    private void refreshRemotePathChecks() {
        for (Map.Entry<String, CheckBox> entry : remotePathChecks.entrySet()) {
            CheckBox check = entry.getValue();
            check.setOnCheckedChangeListener(null);
            check.setChecked(selectedRemotePaths.contains(entry.getKey()));
            String path = entry.getKey();
            check.setOnCheckedChangeListener((button, checked) -> {
                if (checked) selectedRemotePaths.add(path);
                else selectedRemotePaths.remove(path);
            });
        }
    }

    private void cutSelectedRemotePaths() {
        if (selectedRemotePaths.isEmpty()) {
            status("Select one or more files or folders first.");
            return;
        }
        cutRemotePaths.clear();
        cutRemotePaths.addAll(selectedRemotePaths);
        Collections.sort(cutRemotePaths, String.CASE_INSENSITIVE_ORDER);
        status(cutRemotePaths.size() + " path(s) marked for moving. Choose Paste / Move and enter a destination folder.");
    }

    private void showMoveDestinationDialog() {
        if (cutRemotePaths.isEmpty()) {
            status("Use Cut after selecting one or more files or folders.");
            return;
        }
        EditText destination = compactEdit("Destination folder in this repository (blank = repository root)");
        new AlertDialog.Builder(this)
                .setTitle("Paste / Move selected paths")
                .setMessage("The selected files and folders will be moved inside the same GitHub repository. Existing destination paths will not be overwritten.")
                .setView(destination)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Move", (d, w) -> {
                    String folder = destination.getText().toString().trim().replace('\\', '/');
                    if (folder.startsWith("/") || folder.contains("..")) {
                        status("Invalid destination folder. No changes made.");
                        return;
                    }
                    ArrayList<String> sources = new ArrayList<>(cutRemotePaths);
                    new AlertDialog.Builder(this)
                            .setTitle("Confirm repository move")
                            .setMessage("Move " + sources.size() + " selected path(s) to " + (folder.isEmpty() ? "repository root" : folder) + "?\\n\\nThis creates one GitHub commit.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Confirm Move", (dd, ww) -> moveSelectedRemotePaths(sources, folder))
                            .show();
                }).show();
    }

    private void moveSelectedRemotePaths(ArrayList<String> sources, String destinationFolder) {
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        status("Moving selected GitHub paths...");
        worker.execute(() -> {
            try {
                String result = client.movePaths(sources, destinationFolder, "Move selected files and folders with ATG");
                runOnUiThread(() -> {
                    cutRemotePaths.clear();
                    selectedRemotePaths.clear();
                    loadRemoteFiles();
                    status(result);
                });
            } catch (Exception e) {
                runOnUiThread(() -> status("Move failed: " + safeMessage(e)));
            }
        });
    }

    private void confirmDeleteSelectedRemotePaths() {
        if (selectedRemotePaths.isEmpty()) {
            status("Select one or more repository files or folders first.");
            return;
        }
        ArrayList<String> targets = new ArrayList<>(selectedRemotePaths);
        Collections.sort(targets, String.CASE_INSENSITIVE_ORDER);
        StringBuilder message = new StringBuilder();
        message.append("Permanently delete the selected GitHub paths?\n\n");
        for (String path : targets) {
            message.append(remoteDirectoryPaths.contains(path) ? "[FOLDER] " : "[FILE] ")
                    .append(path).append("\n");
        }
        message.append("\nSelecting a folder deletes all files and subfolders inside it. A GitHub commit will be created. This cannot be undone from ATG.");
        new AlertDialog.Builder(this)
                .setTitle("Confirm GitHub deletion")
                .setMessage(message.toString())
                .setNegativeButton("Cancel", (d, w) -> status("Deletion cancelled."))
                .setPositiveButton("Delete permanently", (d, w) -> deleteSelectedRemotePaths(targets))
                .show();
    }

    private void deleteSelectedRemotePaths(ArrayList<String> targets) {
        final GitHubApi client;
        try { client = api(); } catch (Exception e) { status(safeMessage(e)); return; }
        status("Deleting selected GitHub files/folders...");
        worker.execute(() -> {
            try {
                String result = client.deletePaths(targets, "Delete selected files and folders with ATG");
                runOnUiThread(() -> {
                    selectedRemotePaths.clear();
                    loadRemoteFiles();
                    status(result);
                });
            } catch (Exception e) {
                runOnUiThread(() -> status("Delete failed: " + safeMessage(e)));
            }
        });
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
                    remoteFileLabel.setText(found.size() + " matching path(s). File-name search covers files and folders; content search checks up to 500 eligible text files. Tap a file name to open. Sort: " +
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

    private void openWebPage(String url, String message) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
            status(message);
        } catch (Exception e) { status("Cannot open GitHub page: " + safeMessage(e)); }
    }
    private void status(String text) {
        if (statusLabel == null) return;
        String value = text == null ? "" : text;
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.contains("fail") || lower.contains("error") || lower.contains("cannot ") ||
                lower.contains("invalid") || lower.contains("not found") || lower.contains("denied")) {
            statusLabel.setText("🔴 ⊗ Failure: " + value);
            statusLabel.setTextColor(0xFFB42318);
            statusLabel.setBackgroundColor(0xFFFFE8E8);
        } else if (lower.contains("success") || lower.contains("successfully") ||
                lower.contains("saved") || lower.contains("created") || lower.contains("completed") ||
                lower.contains("loaded") || lower.contains("deleted") || lower.contains("updated")) {
            statusLabel.setText("🟢 ● Success: " + value);
            statusLabel.setTextColor(0xFF16803C);
            statusLabel.setBackgroundColor(0xFFE8F7ED);
        } else {
            statusLabel.setText(value);
            statusLabel.setTextColor(0xFF14532D);
            statusLabel.setBackgroundColor(0xFFEAF7EE);
        }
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
        final HashSet<String> lastListedDirectories = new HashSet<>();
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
                item.put("mode", isExecutableProjectFile(entry.path) ? "100755" : "100644"); item.put("type", "blob"); item.put("sha", blob.getString("sha"));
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
            return "Success! " + chosen.size() + " file(s) committed. Missing parent folders were created automatically by GitHub. Commit " + newCommit.getString("sha").substring(0,7);
        }
        ArrayList<String> listFiles() throws Exception {
            JSONObject ref = request("GET", "/repos/" + owner + "/" + repository + "/git/ref/heads/" + enc(branch), null);
            String commitSha = ref.getJSONObject("object").getString("sha");
            JSONObject commit = request("GET", "/repos/" + owner + "/" + repository + "/git/commits/" + commitSha, null);
            String treeSha = commit.getJSONObject("tree").getString("sha");
            JSONObject tree = request("GET", "/repos/" + owner + "/" + repository + "/git/trees/" + treeSha + "?recursive=1", null);
            if (tree.optBoolean("truncated", false)) throw new IOException("Repository tree is too large; GitHub returned a truncated list.");
            JSONArray items = tree.getJSONArray("tree");
            ArrayList<String> result = new ArrayList<>();
            lastListedDirectories.clear();
            for (int i=0;i<items.length();i++) {
                JSONObject item=items.getJSONObject(i);
                String type = item.optString("type");
                if ("blob".equals(type)) result.add(item.getString("path"));
                else if ("tree".equals(type)) {
                    String folder = item.getString("path");
                    result.add(folder);
                    lastListedDirectories.add(folder);
                }
            }
            Collections.sort(result, String.CASE_INSENSITIVE_ORDER);
            return result;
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
        String movePaths(List<String> selected, String destinationFolder, String message) throws Exception {
            if (selected == null || selected.isEmpty()) throw new IOException("No repository paths were selected.");
            String destination = destinationFolder == null ? "" : destinationFolder.trim().replace('\\', '/');
            while (destination.endsWith("/")) destination = destination.substring(0, destination.length() - 1);
            if (destination.startsWith("/") || destination.contains(".."))
                throw new IOException("Unsafe destination folder.");
            JSONObject ref = request("GET", "/repos/" + owner + "/" + repository + "/git/ref/heads/" + enc(branch), null);
            String parentCommitSha = ref.getJSONObject("object").getString("sha");
            JSONObject parentCommit = request("GET", "/repos/" + owner + "/" + repository + "/git/commits/" + parentCommitSha, null);
            String baseTreeSha = parentCommit.getJSONObject("tree").getString("sha");
            JSONObject fullTree = request("GET", "/repos/" + owner + "/" + repository + "/git/trees/" + baseTreeSha + "?recursive=1", null);
            if (fullTree.optBoolean("truncated", false)) throw new IOException("Repository tree is too large for a safe move.");
            JSONArray all = fullTree.getJSONArray("tree");
            HashSet<String> selectedSet = new HashSet<>();
            for (String raw : selected) {
                String path = raw == null ? "" : raw.trim();
                if (path.isEmpty() || path.startsWith("/") || path.contains(".."))
                    throw new IOException("Unsafe source path: " + raw);
                boolean found = false;
                for (int i = 0; i < all.length(); i++) {
                    JSONObject item = all.getJSONObject(i);
                    String itemPath = item.optString("path", "");
                    if (("blob".equals(item.optString("type")) || "commit".equals(item.optString("type"))) &&
                            (itemPath.equals(path) || itemPath.startsWith(path + "/"))) {
                        selectedSet.add(itemPath);
                        found = true;
                    }
                }
                if (!found) throw new IOException("No files found for selected path: " + path);
            }
            JSONArray changes = new JSONArray();
            HashSet<String> destinations = new HashSet<>();
            for (int i = 0; i < all.length(); i++) {
                JSONObject original = all.getJSONObject(i);
                String path = original.optString("path", "");
                String type = original.optString("type", "");
                if (!("blob".equals(type) || "commit".equals(type))) continue;
                if (selectedSet.contains(path)) {
                    String sourceRoot = null;
                    for (String candidate : selected) {
                        String normalized = candidate.trim().replace('\\', '/');
                        if (path.equals(normalized) || path.startsWith(normalized + "/")) {
                            if (sourceRoot == null || normalized.length() > sourceRoot.length()) sourceRoot = normalized;
                        }
                    }
                    String suffix = path.substring(sourceRoot.length());
                    String target = (destination.isEmpty() ? "" : destination + "/") + sourceRoot.substring(sourceRoot.lastIndexOf('/') + 1) + suffix;
                    if (target.equals(path)) throw new IOException("Source and destination are the same: " + path);
                    if (!destinations.add(target)) throw new IOException("Move creates duplicate destination: " + target);
                    for (int j = 0; j < all.length(); j++) {
                        JSONObject other = all.getJSONObject(j);
                        String otherPath = other.optString("path", "");
                        if (!selectedSet.contains(otherPath) && (target.equals(otherPath) || target.startsWith(otherPath + "/") || otherPath.startsWith(target + "/")))
                            throw new IOException("Destination already exists or conflicts: " + target);
                    }
                    JSONObject add = new JSONObject();
                    add.put("path", target);
                    add.put("mode", original.optString("mode", "100644"));
                    add.put("type", type);
                    add.put("sha", original.getString("sha"));
                    changes.put(add);
                    JSONObject remove = new JSONObject();
                    remove.put("path", path);
                    remove.put("mode", original.optString("mode", "100644"));
                    remove.put("type", type);
                    remove.put("sha", JSONObject.NULL);
                    changes.put(remove);
                }
            }
            if (destinations.isEmpty()) throw new IOException("No files were found to move.");
            JSONObject treeBody = new JSONObject();
            treeBody.put("base_tree", baseTreeSha);
            treeBody.put("tree", changes);
            JSONObject newTree = request("POST", "/repos/" + owner + "/" + repository + "/git/trees", treeBody);
            JSONObject commitBody = new JSONObject();
            commitBody.put("message", message == null || message.trim().isEmpty() ? "Move selected paths with ATG" : message);
            commitBody.put("tree", newTree.getString("sha"));
            JSONArray parents = new JSONArray(); parents.put(parentCommitSha);
            commitBody.put("parents", parents);
            JSONObject newCommit = request("POST", "/repos/" + owner + "/" + repository + "/git/commits", commitBody);
            JSONObject update = new JSONObject(); update.put("sha", newCommit.getString("sha"));
            request("PATCH", "/repos/" + owner + "/" + repository + "/git/refs/heads/" + enc(branch), update);
            return "Moved " + destinations.size() + " file(s) from " + selected.size() +
                    " selected path(s). Commit " + newCommit.getString("sha").substring(0, 7);
        }

        String deletePaths(List<String> selected, String message) throws Exception {
            if (selected == null || selected.isEmpty()) throw new IOException("No repository paths were selected.");
            JSONObject ref = request("GET", "/repos/" + owner + "/" + repository + "/git/ref/heads/" + enc(branch), null);
            String parentCommitSha = ref.getJSONObject("object").getString("sha");
            JSONObject parentCommit = request("GET", "/repos/" + owner + "/" + repository + "/git/commits/" + parentCommitSha, null);
            String baseTreeSha = parentCommit.getJSONObject("tree").getString("sha");
            JSONObject fullTree = request("GET", "/repos/" + owner + "/" + repository + "/git/trees/" + baseTreeSha + "?recursive=1", null);
            if (fullTree.optBoolean("truncated", false)) throw new IOException("Repository tree is too large for a safe folder deletion.");
            JSONArray all = fullTree.getJSONArray("tree");
            HashSet<String> deleteSet = new HashSet<>();
            for (String selectedPath : selected) {
                String normalized = selectedPath == null ? "" : selectedPath.trim();
                if (normalized.isEmpty() || normalized.startsWith("/") || normalized.contains(".."))
                    throw new IOException("Unsafe repository path: " + selectedPath);
                boolean found = false;
                for (int i=0;i<all.length();i++) {
                    JSONObject item = all.getJSONObject(i);
                    String path = item.optString("path", "");
                    String type = item.optString("type");
                    if (("blob".equals(type) || "commit".equals(type)) &&
                            (path.equals(normalized) || path.startsWith(normalized + "/"))) {
                        deleteSet.add(path);
                        found = true;
                    }
                }
                if (!found) throw new IOException("No files found for selected path: " + normalized);
            }
            if (deleteSet.isEmpty()) throw new IOException("The selected paths contain no files.");
            JSONArray changes = new JSONArray();
            ArrayList<String> sorted = new ArrayList<>(deleteSet);
            Collections.sort(sorted, String.CASE_INSENSITIVE_ORDER);
            for (String path : sorted) {
                JSONObject entry = new JSONObject();
                entry.put("path", path);
                for (int i=0;i<all.length();i++) {
                    JSONObject original = all.getJSONObject(i);
                    if (path.equals(original.optString("path"))) {
                        entry.put("mode", original.optString("mode", "100644"));
                        entry.put("type", original.optString("type", "blob"));
                        break;
                    }
                }
                entry.put("sha", JSONObject.NULL);
                changes.put(entry);
            }
            JSONObject treeBody = new JSONObject();
            treeBody.put("base_tree", baseTreeSha);
            treeBody.put("tree", changes);
            JSONObject newTree = request("POST", "/repos/" + owner + "/" + repository + "/git/trees", treeBody);
            JSONObject commitBody = new JSONObject();
            commitBody.put("message", message == null || message.trim().isEmpty() ? "Delete selected paths with ATG" : message);
            commitBody.put("tree", newTree.getString("sha"));
            JSONArray parents = new JSONArray(); parents.put(parentCommitSha);
            commitBody.put("parents", parents);
            JSONObject newCommit = request("POST", "/repos/" + owner + "/" + repository + "/git/commits", commitBody);
            JSONObject update = new JSONObject(); update.put("sha", newCommit.getString("sha"));
            request("PATCH", "/repos/" + owner + "/" + repository + "/git/refs/heads/" + enc(branch), update);
            return "Deleted " + deleteSet.size() + " file(s) from " + selected.size() +
                    " selected path(s). Commit " + newCommit.getString("sha").substring(0,7);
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
        JSONObject latestAndroidWorkflowRun() throws Exception {
            JSONObject workflowResult = request("GET", "/repos/" + owner + "/" + repository + "/actions/workflows?per_page=100", null);
            JSONArray workflows = workflowResult.optJSONArray("workflows");
            if (workflows == null || workflows.length() == 0) throw new IOException("No GitHub Actions workflows are available to this token.");
            long workflowId = -1;
            String selectedName = "";
            for (int i=0;i<workflows.length();i++) {
                JSONObject workflow = workflows.getJSONObject(i);
                String name = workflow.optString("name", "");
                String path = workflow.optString("path", "").replace("\\", "/");
                if ("Android Build".equalsIgnoreCase(name) || path.toLowerCase(Locale.ROOT).endsWith("/android.yml") || "android.yml".equalsIgnoreCase(path)) {
                    workflowId = workflow.optLong("id", -1);
                    selectedName = name;
                    if (workflowId > 0) break;
                }
            }
            if (workflowId <= 0) throw new IOException("Could not identify the Android Build workflow. Expected workflow name 'Android Build' or path .github/workflows/android.yml.");
            JSONObject runsResult = request("GET", "/repos/" + owner + "/" + repository + "/actions/workflows/" + workflowId + "/runs?per_page=1", null);
            JSONArray runs = runsResult.optJSONArray("workflow_runs");
            if (runs == null || runs.length() == 0) return null;
            JSONObject run = runs.getJSONObject(0);
            run.put("name", selectedName.isEmpty() ? run.optString("name", "Android Build") : selectedName);
            return run;
        }

        String downloadRunLogsText(long runId) throws Exception {
            URL url = new URL(api + "/repos/" + owner + "/" + repository + "/actions/runs/" + runId + "/logs");
            for (int redirects = 0; redirects <= 5; redirects++) {
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("GET"); c.setConnectTimeout(20000); c.setReadTimeout(120000);
                c.setInstanceFollowRedirects(false); c.setRequestProperty("User-Agent", "ATG-Android");
                if ("api.github.com".equalsIgnoreCase(url.getHost())) {
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    c.setRequestProperty("Authorization", "Bearer " + token);
                    c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
                }
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String location = c.getHeaderField("Location"); c.disconnect();
                    if (location == null) throw new IOException("GitHub logs redirect has no location.");
                    url = new URL(url, location); continue;
                }
                if (code < 200 || code >= 300) { c.disconnect(); throw new IOException("GitHub logs HTTP " + code); }
                StringBuilder text = new StringBuilder();
                final int totalLimit = 1536 * 1024;
                final int entryLimit = 512 * 1024;
                try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(c.getInputStream())) {
                    java.util.zip.ZipEntry entry;
                    byte[] buffer = new byte[8192];
                    while ((entry = zip.getNextEntry()) != null && text.length() < totalLimit) {
                        text.append("\n--- ").append(entry.getName()).append(" ---\n");
                        int n; int entrySize = 0;
                        while ((n = zip.read(buffer)) != -1 && entrySize < entryLimit && text.length() < totalLimit) {
                            int keep = Math.min(n, Math.min(entryLimit - entrySize, totalLimit - text.length()));
                            if (keep > 0) text.append(new String(buffer, 0, keep, StandardCharsets.UTF_8));
                            entrySize += n;
                        }
                        if (entrySize >= entryLimit) text.append("\n[This log file was truncated at 512 KB. Other log files may follow.]\n");
                        zip.closeEntry();
                    }
                    if (text.length() >= totalLimit) text.append("\n[Build log archive excerpt reached the 1.5 MB safety limit.]\n");
                } finally { c.disconnect(); }
                return text.toString();
            }
            throw new IOException("Too many redirects while retrieving build logs.");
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
