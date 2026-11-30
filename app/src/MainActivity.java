package com.atg.explorer;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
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
    private LinearLayout root, fileList;
    private EditText tokenInput, repoInput, branchInput, messageInput;
    private TextView folderLabel, statusLabel;
    private CheckBox selectAll;
    private DocumentFile selectedFolder;
    private final ArrayList<FileEntry> entries = new ArrayList<>();
    private final HashSet<String> selectedPaths = new HashSet<>();
    private final HashMap<String, CheckBox> rowChecks = new HashMap<>();

    private static class FileEntry {
        DocumentFile file;
        String path;
        FileEntry(DocumentFile f, String p) { file = f; path = p; }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        String saved = decryptToken();
        if (saved != null) tokenInput.setText(saved);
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
        title.setText("ATG  |  Android to GitHub");
        title.setTextSize(23);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFF17243A);
        add(title, 12);

        TextView subtitle = new TextView(this);
        subtitle.setText("File Explorer  •  Repository Uploader");
        subtitle.setTextSize(14);
        subtitle.setTextColor(0xFF566273);
        add(subtitle, 16);

        section("1. GitHub connection");
        tokenInput = edit("Personal Access Token", true);
        tokenInput.setHint("github_pat_...");
        repoInput = edit("Repository: owner/repository", false);
        repoInput.setHint("username/project");
        branchInput = edit("Branch", false);
        branchInput.setText("main");
        messageInput = edit("Commit message", false);
        messageInput.setText("Upload files with ATG");

        Button saveToken = button("Save Token Securely");
        saveToken.setOnClickListener(v -> {
            String token = tokenInput.getText().toString().trim();
            if (token.isEmpty()) { status("Enter a GitHub token first."); return; }
            try {
                encryptToken(token);
                status("Token encrypted and saved on this device.");
            } catch (Exception e) { status("Token save failed: " + e.getMessage()); }
        });
        add(saveToken, 8);

        section("2. Android file explorer");
        Button choose = button("Choose Folder");
        choose.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, PICK_FOLDER);
        });
        add(choose, 8);

        folderLabel = new TextView(this);
        folderLabel.setText("No folder selected");
        folderLabel.setTextColor(0xFF344054);
        add(folderLabel, 8);

        selectAll = new CheckBox(this);
        selectAll.setText("Select all files");
        selectAll.setOnCheckedChangeListener((b, checked) -> {
            for (FileEntry e : entries) {
                if (checked) selectedPaths.add(e.path); else selectedPaths.remove(e.path);
                CheckBox cb = rowChecks.get(e.path);
                if (cb != null) cb.setChecked(checked);
            }
        });
        add(selectAll, 4);

        fileList = new LinearLayout(this);
        fileList.setOrientation(LinearLayout.VERTICAL);
        fileList.setPadding(8, 8, 8, 8);
        fileList.setBackgroundColor(0xFFFFFFFF);
        add(fileList, 12);

        section("3. Upload to GitHub");
        Button upload = button("Upload Selected Files + Commit");
        upload.setOnClickListener(v -> startUpload());
        add(upload, 8);

        Button refresh = button("Refresh Folder List");
        refresh.setOnClickListener(v -> {
            if (selectedFolder != null) scanFolder();
        });
        add(refresh, 8);

        statusLabel = new TextView(this);
        statusLabel.setText("Ready.");
        statusLabel.setTextColor(0xFF14532D);
        statusLabel.setTextSize(14);
        statusLabel.setPadding(8, 12, 8, 12);
        add(statusLabel, 8);

        TextView note = new TextView(this);
        note.setText("Token safety: ATG encrypts the token with Android Keystore. Give the token Contents: Read and write permission. Never share your token or commit it to a repository.");
        note.setTextSize(12);
        note.setTextColor(0xFF667085);
        add(note, 8);
    }

    private void add(View v, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(bottom);
        root.addView(v, p);
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void section(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(17);
        t.setTypeface(null, Typeface.BOLD);
        t.setTextColor(0xFF1D3557);
        t.setPadding(0, dp(12), 0, dp(6));
        add(t, 4);
    }

    private EditText edit(String label, boolean password) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setTextSize(14);
        e.setHint(label);
        e.setPadding(dp(12), dp(8), dp(12), dp(8));
        e.setBackgroundColor(0xFFFFFFFF);
        if (password) e.setInputType(0x00000081);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(48));
        p.bottomMargin = dp(8);
        root.addView(e, p);
        return e;
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF2457A6));
        return b;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_FOLDER && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            selectedFolder = DocumentFile.fromTreeUri(this, uri);
            if (selectedFolder != null) {
                folderLabel.setText("Folder: " + selectedFolder.getName());
                scanFolder();
            }
        }
    }

    private void scanFolder() {
        entries.clear();
        selectedPaths.clear();
        rowChecks.clear();
        fileList.removeAllViews();
        if (selectedFolder != null) walk(selectedFolder, "");
        for (FileEntry entry : entries) {
            CheckBox cb = new CheckBox(this);
            cb.setText(entry.path + "   (" + readableSize(entry.file.length()) + ")");
            cb.setTextSize(13);
            cb.setTextColor(0xFF202938);
            cb.setOnCheckedChangeListener((button, checked) -> {
                if (checked) selectedPaths.add(entry.path); else selectedPaths.remove(entry.path);
            });
            rowChecks.put(entry.path, cb);
            fileList.addView(cb);
        }
        selectAll.setChecked(false);
        status(entries.size() + " file(s) found.");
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
            if (child.isDirectory()) walk(child, path);
            else if (child.isFile()) entries.add(new FileEntry(child, path));
        }
    }

    private String readableSize(long n) {
        if (n < 1024) return n + " B";
        if (n < 1024 * 1024) return String.format(Locale.US, "%.1f KB", n / 1024.0);
        return String.format(Locale.US, "%.1f MB", n / (1024.0 * 1024.0));
    }

    private void startUpload() {
        String token = tokenInput.getText().toString().trim();
        String repo = repoInput.getText().toString().trim();
        String branch = branchInput.getText().toString().trim();
        String message = messageInput.getText().toString().trim();
        if (token.isEmpty() || repo.split("/").length != 2 || branch.isEmpty() || message.isEmpty()) {
            status("Complete token, owner/repository, branch and commit message.");
            return;
        }
        if (selectedPaths.isEmpty()) { status("Choose a folder and select at least one file."); return; }
        try { encryptToken(token); } catch (Exception e) { status("Could not securely save token: " + e.getMessage()); return; }
        ArrayList<FileEntry> chosen = new ArrayList<>();
        for (FileEntry entry : entries) if (selectedPaths.contains(entry.path)) chosen.add(entry);
        status("Uploading " + chosen.size() + " file(s)...");
        worker.execute(() -> {
            try {
                GitHubUploader uploader = new GitHubUploader(token, repo, branch);
                String result = uploader.upload(chosen, message);
                runOnUiThread(() -> status(result));
            } catch (Exception e) {
                runOnUiThread(() -> status("Upload failed: " + e.getMessage()));
            }
        });
    }

    private void status(String text) {
        if (statusLabel != null) statusLabel.setText(text);
    }

    private void encryptToken(String token) throws Exception {
        SecretKey key = getOrCreateKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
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
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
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

    @Override protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
    }

    private class GitHubUploader {
        private final String token, owner, repository, branch;
        private final String api = "https://api.github.com";
        GitHubUploader(String t, String repo, String b) {
            token = t;
            String[] parts = repo.split("/");
            owner = parts[0]; repository = parts[1]; branch = b;
        }

        String upload(ArrayList<FileEntry> chosen, String message) throws Exception {
            JSONObject ref = request("GET", "/repos/" + owner + "/" + repository
                    + "/git/ref/heads/" + enc(branch), null);
            String baseCommit = ref.getJSONObject("object").getString("sha");
            JSONObject commit = request("GET", "/repos/" + owner + "/" + repository
                    + "/git/commits/" + baseCommit, null);
            String baseTree = commit.getJSONObject("tree").getString("sha");

            JSONArray treeEntries = new JSONArray();
            for (FileEntry entry : chosen) {
                byte[] bytes;
                try (InputStream in = getContentResolver().openInputStream(entry.file.getUri());
                     ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    if (in == null) throw new IOException("Cannot read " + entry.path);
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    bytes = out.toByteArray();
                }
                JSONObject blobBody = new JSONObject();
                blobBody.put("content", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP));
                blobBody.put("encoding", "base64");
                JSONObject blob = request("POST", "/repos/" + owner + "/" + repository + "/git/blobs", blobBody);
                JSONObject item = new JSONObject();
                item.put("path", entry.path);
                item.put("mode", "100644");
                item.put("type", "blob");
                item.put("sha", blob.getString("sha"));
                treeEntries.put(item);
            }

            JSONObject treeBody = new JSONObject();
            treeBody.put("base_tree", baseTree);
            treeBody.put("tree", treeEntries);
            JSONObject tree = request("POST", "/repos/" + owner + "/" + repository + "/git/trees", treeBody);

            JSONObject commitBody = new JSONObject();
            commitBody.put("message", message);
            commitBody.put("tree", tree.getString("sha"));
            JSONArray parents = new JSONArray();
            parents.put(baseCommit);
            commitBody.put("parents", parents);
            JSONObject newCommit = request("POST", "/repos/" + owner + "/" + repository + "/git/commits", commitBody);

            JSONObject update = new JSONObject();
            update.put("sha", newCommit.getString("sha"));
            update.put("force", false);
            request("PATCH", "/repos/" + owner + "/" + repository + "/git/refs/heads/" + enc(branch), update);
            return "Success! " + chosen.size() + " file(s) committed to " + owner + "/" + repository
                    + " (" + branch + "). Commit: " + newCommit.getString("sha").substring(0, 7);
        }

        JSONObject request(String method, String path, JSONObject body) throws Exception {
            HttpURLConnection c = (HttpURLConnection) new URL(api + path).openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(20000);
            c.setReadTimeout(60000);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("Authorization", "Bearer " + token);
            c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            c.setRequestProperty("User-Agent", "ATG-Android");
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = c.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            String response;
            try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                response = out.toString("UTF-8");
            } finally { c.disconnect(); }
            if (code < 200 || code >= 300) {
                String detail = response;
                try { detail = new JSONObject(response).optString("message", response); } catch (Exception ignored) {}
                throw new IOException("GitHub HTTP " + code + ": " + detail);
            }
            return new JSONObject(response);
        }

        String enc(String value) throws Exception {
            return java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        }
    }
}
