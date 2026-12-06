package com.example.codeeditor;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RectShape;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.documentfile.provider.DocumentFile;
import androidx.lifecycle.LifecycleOwnerKt;
import androidx.lifecycle.ViewModelProvider;

import com.example.codeeditor.activities.TermuxConnectionActivity;
import com.example.codeeditor.composables.TerminalPanelHost;
import com.example.codeeditor.git.GitActions;
import com.example.codeeditor.git.GitAuthorPrefs;
import com.example.codeeditor.git.GitProject;
import com.example.codeeditor.git.GitDiff;
import com.example.codeeditor.git.GitPanelState;
import com.example.codeeditor.git.GitRow;
import com.example.codeeditor.git.GitService;
import com.example.codeeditor.git.TreeMarksKt;
import com.example.codeeditor.terminal.ProjectPathsKt;
import com.example.codeeditor.termux.TermuxSession;
import com.example.codeeditor.termux.ssh.SshProfile;
import com.example.codeeditor.ui.theme.ThemeManager;
import com.example.codeeditor.viewmodels.FileVM;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {

    private WebView codeView;
    private View sidePanel;
    /** Sidebar icon → the panel it shows. */
    private final LinkedHashMap<View, View> panelsByIcon = new LinkedHashMap<>();
    private View shownPanel; // null while the side panel is collapsed
    private TextView editorTab;
    private TextView terminalTab;
    private View diffTabGroup;
    private TextView diffTab;
    /** The diff tab's content; null while there's no diff tab. */
    private GitDiff shownDiff;
    /** Whether the diff tab is the shown one. */
    private boolean diffSelected = false;
    private View terminalView; // created on first show
    private boolean terminalShown = false;
    private HashMap<Object, Boolean> canBeEnabled;
    private String currentFileName;
    private String currentProjectPath;
    private Uri currentFileUri;
    private Uri currentDirectoryUri;
    private String savedContent;
    private GitActions git;

    public String currentLanguage = "English";
    public FileVM fileVM;

    public static class DirItem {
        public final String displayName;
        public final File localFile;
        public final DocumentFile docFile;
        public final Uri uri;

        public DirItem(String displayName, File localFile, DocumentFile docFile, Uri uri) {
            this.displayName = displayName;
            this.localFile = localFile;
            this.docFile = docFile;
            this.uri = uri;
        }

        @NonNull
        @Override
        public String toString() {
            return displayName;
        }
    }

    public List<DirItem> getRecursiveDirectories() {
        List<DirItem> list = new ArrayList<>();
        if (currentDirectoryUri != null) {
            DocumentFile rootDoc = DocumentFile.fromTreeUri(this, currentDirectoryUri);
            if (rootDoc != null && rootDoc.isDirectory()) {
                collectDocumentDirectories(rootDoc, "", list);
            }
        } else {
            File rootDir = null;
            if (currentProjectPath != null && !currentProjectPath.isEmpty()) {
                rootDir = FilesController.getFileByPath(currentProjectPath, this);
            }
            if (rootDir == null || !rootDir.exists()) {
                rootDir = getFilesDir();
            }
            collectLocalDirectories(rootDir, "", list);
        }
        if (list.isEmpty()) {
            list.add(new DirItem("Root", getFilesDir(), null, Uri.fromFile(getFilesDir())));
        }
        return list;
    }

    private void collectLocalDirectories(File dir, String indent, List<DirItem> list) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        String name = indent.isEmpty() ? (dir.getName().isEmpty() ? "Root" : dir.getName()) : indent + dir.getName();
        list.add(new DirItem(name, dir, null, Uri.fromFile(dir)));
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory() && DirectoryTreeController.isShown(child.getName())) {
                    collectLocalDirectories(child, indent + "   📁 ", list);
                }
            }
        }
    }

    private void collectDocumentDirectories(DocumentFile doc, String indent, List<DirItem> list) {
        if (doc == null || !doc.isDirectory()) return;
        String name = indent.isEmpty() ? (doc.getName() == null ? "Root" : doc.getName()) : indent + doc.getName();
        list.add(new DirItem(name, null, doc, doc.getUri()));
        DocumentFile[] children = doc.listFiles();
        if (children != null) {
            for (DocumentFile child : children) {
                if (child.isDirectory() && DirectoryTreeController.isShown(child.getName())) {
                    collectDocumentDirectories(child, indent + "   📁 ", list);
                }
            }
        }
    }

    private final ActivityResultLauncher<String[]> openDocumentLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                if (uri != null) {
                    keepUriPermission(uri);
                    openFileFromUri(uri);
                }
            }
    );

    private final ActivityResultLauncher<Uri> openDirectoryLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(),
            uri -> {
                if (uri != null) {
                    keepUriPermission(uri);
                    openDirectoryFromUri(uri);
                }
            }
    );

    /**
     * Keeps the picker's grant after the app restarts: the write grant too, or saving fails after
     * "Continue project". Falls back to reading only when the provider didn't grant writing.
     */
    private void keepUriPermission(Uri uri) {
        int readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        try {
            getContentResolver().takePersistableUriPermission(uri, readWrite);
        } catch (SecurityException noWriteGrant) {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {}
        }
    }

    public void openFilePicker() {
        openDocumentLauncher.launch(new String[]{"*/*"});
    }

    public void openDirectoryPicker() {
        openDirectoryLauncher.launch(null);
    }

    public void openFileFromUri(Uri uri) {
        if (uri.equals(currentFileUri)) {
            // Reloading it from disk would discard unsaved edits.
            CodeEditorController.EnableCodeEditor(this);
            return;
        }

        try {
            String content = readUri(uri);
            String fileName = getFileNameFromUri(uri);
            if (fileName == null) fileName = "file.txt";

            saveOpenFile(false);
            showFile(uri, fileName, content);
        } catch (Exception e) {
            Log.e("MainActivity", "Error opening file from Uri: " + uri, e);
            Toast.makeText(this, "Failed to open file: " + e.getLocalizedMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String readUri(Uri uri) throws IOException {
        StringBuilder stringBuilder = new StringBuilder();
        try (InputStream inputStream = getContentResolver().openInputStream(uri)) {
            if (inputStream == null) throw new IOException("No input stream for " + uri);
            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                stringBuilder.append(line).append("\n");
            }
        }
        return stringBuilder.toString();
    }

    /** @param uri null for a file under the app's files dir, which {@code name} is then relative to */
    private void showFile(Uri uri, String name, String content) {
        currentFileUri = uri;
        currentFileName = name;
        savedContent = content;
        updateEditorTab();
        CodeEditorController.EnableCodeEditor(this);
        CodeEditorController.setCode(content, this);
    }

    /** The open file's content as last read from or written to disk; null when no file is open. */
    public String getSavedContent() {
        return savedContent;
    }

    /**
     * Writes the editor content to where the open file came from. Asynchronous, but it reads the
     * editor before any later {@link CodeEditorController#setCode} replaces it.
     *
     * @param force also write an unchanged file (otherwise its new mtime would make `make` rebuild)
     */
    public void saveOpenFile(boolean force) {
        saveOpenFile(force, null);
    }

    /** @param onSaved run once the file is on disk (or nothing needed saving); not run if saving failed */
    public void saveOpenFile(boolean force, @Nullable Runnable onSaved) {
        final Uri uri = currentFileUri;
        final String name = currentFileName;
        final String contentOnDisk = savedContent;
        final Runnable then = onSaved != null ? onSaved : () -> {};
        if (uri == null && name == null) {
            then.run();
            return;
        }
        CodeEditorController.getCode(this, content -> {
            if (content == null) {
                Toast.makeText(this, "Couldn't read the editor, file not saved", Toast.LENGTH_LONG).show();
                return;
            }
            if (!force && content.equals(contentOnDisk)) {
                then.run();
                return;
            }
            boolean saved = uri != null ? writeToUri(uri, content) : FilesController.saveFile(name, content, this);
            boolean stillOpen = Objects.equals(uri, currentFileUri) && Objects.equals(name, currentFileName);
            if (saved && stillOpen) savedContent = content;
            if (saved) {
                // Its Git status may have changed.
                git.refresh();
                then.run();
            }
        });
    }

    private boolean writeToUri(Uri uri, String content) {
        try (OutputStream os = getContentResolver().openOutputStream(uri, "wt")) {
            if (os == null) throw new IOException("No output stream for " + uri);
            os.write(content.getBytes(StandardCharsets.UTF_8));
            Toast.makeText(this, "File saved", Toast.LENGTH_SHORT).show();
            return true;
        } catch (Exception e) {
            Log.e("MainActivity", "Error saving " + uri, e);
            Toast.makeText(this, "Error saving file: " + e.getLocalizedMessage(), Toast.LENGTH_LONG).show();
            return false;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Files may have changed in other apps, e.g. Termux.
        git.refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveOpenFile(false);
    }

    private void saveSessionToPrefs() {
        SharedPreferences prefs = getSharedPreferences("app_session", MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString("last_project_path", currentProjectPath);
        editor.putString("last_directory_uri", currentDirectoryUri != null ? currentDirectoryUri.toString() : null);
        editor.apply();
    }

    public void openDirectoryFromUri(Uri uri) {
        try {
            currentDirectoryUri = uri;
            DocumentFile docFile = DocumentFile.fromTreeUri(this, uri);
            if (docFile != null) {
                currentProjectPath = uri.toString();
                DirectoryTreeController.setEnabledForDocumentFile(this, docFile);
                saveSessionToPrefs();
                onProjectChanged();
            }
        } catch (Exception e) {
            Log.e("MainActivity", "Error opening directory: " + uri, e);
            Toast.makeText(this, "Failed to open directory: " + e.getLocalizedMessage(), Toast.LENGTH_LONG).show();
        }
    }

    public void createNewFileInOpenedFolder(String fileName, DirItem targetDirItem) throws Exception {
        if (fileName == null || fileName.trim().isEmpty()) {
            throw new Exception("File name cannot be empty");
        }
        fileName = fileName.trim();

        if (targetDirItem != null && targetDirItem.docFile != null) {
            DocumentFile docDir = targetDirItem.docFile;
            DocumentFile existing = docDir.findFile(fileName);
            if (existing != null && existing.exists()) {
                throw new Exception("File " + fileName + " already exists in folder");
            }

            String extension = "";
            int dotIndex = fileName.lastIndexOf('.');
            if (dotIndex > 0) {
                extension = fileName.substring(dotIndex + 1);
            }
            String mimeType = null;
            if (!extension.isEmpty()) {
                mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.toLowerCase());
            }
            if (mimeType == null) {
                mimeType = "*/*";
            }

            DocumentFile newDoc = docDir.createFile(mimeType, fileName);
            if (newDoc != null) {
                openFileFromUri(newDoc.getUri());
                if (currentDirectoryUri != null) {
                    DocumentFile rootDoc = DocumentFile.fromTreeUri(this, currentDirectoryUri);
                    if (rootDoc != null) DirectoryTreeController.setEnabledForDocumentFile(this, rootDoc);
                }
                Toast.makeText(this, "File created: " + newDoc.getName(), Toast.LENGTH_SHORT).show();
                return;
            }
        }

        File targetDir = (targetDirItem != null) ? targetDirItem.localFile : null;
        if (targetDir == null || !targetDir.exists()) {
            if (currentProjectPath != null && !currentProjectPath.isEmpty()) {
                targetDir = FilesController.getFileByPath(currentProjectPath, this);
            }
            if (targetDir == null || !targetDir.exists()) {
                targetDir = getFilesDir();
            }
        }

        File newFile = new File(targetDir, fileName);
        if (newFile.exists()) {
            throw new Exception("File " + fileName + " already exists");
        }

        String templateText = "";
        if (fileName.endsWith(".cpp")) {
            templateText = "#include <iostream>\n\nint main() {\n    std::cout << \"Hello World!\\n\";\n    return 0;\n}";
        } else if (fileName.endsWith(".java")) {
            String className = fileName.contains(".") ? fileName.substring(0, fileName.indexOf('.')) : fileName;
            templateText = "public class " + className + " {\n    public static void main(String[] args) {\n        System.out.println(\"Hello World!\");\n    }\n}";
        }

        FileOutputStream fos = new FileOutputStream(newFile);
        fos.write(templateText.getBytes());
        fos.close();

        saveOpenFile(false);
        showFile(null, newFile.getName(), templateText);

        if (currentProjectPath != null && !currentProjectPath.isEmpty()) {
            DirectoryTreeController.setEnabled(this);
        } else {
            currentProjectPath = targetDir.getName();
            DirectoryTreeController.setEnabled(this);
        }

        Toast.makeText(this, "File created: " + fileName, Toast.LENGTH_SHORT).show();
    }

    private String getFileNameFromUri(Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (index != -1) {
                        result = cursor.getString(index);
                    }
                }
            } catch (Exception ignored) {}
        }
        if (result == null) {
            result = uri.getPath();
            if (result != null) {
                int cut = result.lastIndexOf('/');
                if (cut != -1) {
                    result = result.substring(cut + 1);
                }
            }
        }
        return result;
    }

    /** A picked folder is the project only while it is open; "Close folder" clears just the project path. */
    private boolean isPickedFolderOpen() {
        return currentDirectoryUri != null && currentDirectoryUri.toString().equals(currentProjectPath);
    }

    public boolean isProjectOpen() {
        return isPickedFolderOpen() || (currentProjectPath != null && !currentProjectPath.isEmpty());
    }

    private GitProject gitProject() {
        if (isPickedFolderOpen()) {
            String path = ProjectPathsKt.filesystemPathOf(currentDirectoryUri);
            return path != null ? new GitProject.Local(path) : GitProject.NotLocal.INSTANCE;
        }
        if (!isProjectOpen()) return GitProject.None.INSTANCE;
        File dir = FilesController.getFileByPath(currentProjectPath, this);
        return dir != null ? new GitProject.Local(dir.getAbsolutePath()) : GitProject.None.INSTANCE;
    }

    private GitActions createGitActions() {
        return new GitActions(
                LifecycleOwnerKt.getLifecycleScope(this),
                this::gitProject,
                () -> GitAuthorPrefs.get(this),
                then -> saveOpenFile(false, then),
                message -> Toast.makeText(this, message, Toast.LENGTH_LONG).show(),
                // A repository in the app's files dir itself (made by older versions) mustn't swallow its projects.
                path -> GitService.Companion.forProject(path, TermuxSession.getShared(), getFilesDir()),
                this::showGitState,
                this::reloadAfterGit
        );
    }

    public GitActions getGit() {
        return git;
    }

    private void showGitState(GitPanelState state) {
        GithubBar<?> githubBar = findViewById(R.id.githubBar);
        githubBar.show(state);
        DirectoryTreeController.setMarks(this, state instanceof GitPanelState.Repo
                ? TreeMarksKt.treeMarks(((GitPanelState.Repo) state).getStatus(), ((GitPanelState.Repo) state).getProjectPath())
                : Collections.emptyMap());
    }

    /** Git changed files on disk: the tree may have gained or lost some, and the open file may be one of them. */
    private void reloadAfterGit() {
        refreshProjectTree();
        reloadOpenFile();
    }

    private void refreshProjectTree() {
        if (isPickedFolderOpen()) {
            DocumentFile rootDoc = DocumentFile.fromTreeUri(this, currentDirectoryUri);
            if (rootDoc != null) DirectoryTreeController.setEnabledForDocumentFile(this, rootDoc);
        } else {
            DirectoryTreeController.setEnabled(this);
        }
    }

    /**
     * Shows the open file as it now is on disk, or closes it if it's gone. Git actions save first, so there are
     * no unsaved edits to lose.
     */
    private void reloadOpenFile() {
        if (currentFileUri == null && currentFileName == null) return;
        String content;
        try {
            content = currentFileUri != null ? readUri(currentFileUri) : FilesController.getFilesInside(currentFileName, this);
        } catch (Exception gone) {
            // Saving it later would bring it back.
            closeFileWithoutSaving();
            return;
        }
        if (!content.equals(savedContent)) showFile(currentFileUri, currentFileName, content);
    }

    private void closeFileWithoutSaving() {
        currentFileUri = null;
        currentFileName = null;
        savedContent = null;
        updateEditorTab();
        CodeEditorController.DisableCodeEditor(this);
    }

    public void gitInit() {
        git.init();
    }

    public void gitPush() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Git Push");

        final EditText input = new EditText(this);
        input.setHint("Username or Personal Access Token (optional)");
        builder.setView(input);

        builder.setPositiveButton("Push", (dialog, which) -> git.push(input.getText().toString(), ""));
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    public void gitAddRemote() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Add Git Remote");

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        final EditText inputName = new EditText(this);
        inputName.setHint("Remote Name (e.g. origin)");
        layout.addView(inputName);

        final EditText inputUrl = new EditText(this);
        inputUrl.setHint("Remote URL (e.g. https://github.com/...)");
        layout.addView(inputUrl);

        builder.setView(layout);
        builder.setPositiveButton("Add", (dialog, which) ->
                git.addRemote(inputName.getText().toString(), inputUrl.getText().toString()));
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    private void requestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception e) {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                    startActivity(intent);
                }
            }
        } else {
            ActivityCompat.requestPermissions(
                this,
                new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                },
                1
            );
        }
    }

    public void updateThemeColors() {
        boolean isDark = ThemeManager.INSTANCE.isDark(ThemeManager.INSTANCE.getColorMode(this));
        
        int surfaceColor = isDark ? getColor(R.color.purple_0) : getColor(R.color.purple_5);
        int borderColor = getColor(R.color.purple_3);
        int codeBgColor = isDark ? getColor(R.color.darker_dark_gray) : getColor(R.color.white);

        View upperPanel = findViewById(R.id.upperPanelLayout);
        if (upperPanel != null) {
            upperPanel.setBackground(createPanelDrawable(surfaceColor, borderColor, true, false, false, false));
        }

        View explorerLayout = findViewById(R.id.ExplorerLayout);
        if (explorerLayout != null) {
            explorerLayout.setBackground(createPanelDrawable(surfaceColor, borderColor, false, true, false, true));
        }

        View codeTextLayout = findViewById(R.id.CodeTextLayout);
        if (codeTextLayout != null) {
            codeTextLayout.setBackground(createPanelDrawable(codeBgColor, borderColor, false, false, true, false));
        }
    }

    private LayerDrawable createPanelDrawable(int fillColor, int borderColor, boolean bottomShadow, boolean rightShadow, boolean topShadow, boolean leftShadow) {
        ShapeDrawable border = new ShapeDrawable(new RectShape());
        border.getPaint().setColor(borderColor);

        ShapeDrawable fill = new ShapeDrawable(new RectShape());
        fill.getPaint().setColor(fillColor);

        Drawable[] layers = new Drawable[]{border, fill};
        LayerDrawable ld = new LayerDrawable(layers);

        int left = leftShadow ? 3 : 0;
        int top = topShadow ? 3 : 0;
        int right = rightShadow ? 3 : 0;
        int bottom = bottomShadow ? 3 : 0;
        ld.setLayerInset(1, left, top, right, bottom);
        return ld;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("currentProjectPath", currentProjectPath);
        outState.putString("currentFileName", currentFileName);
        outState.putBoolean("terminalShown", terminalShown);
        outState.putInt("shownPanel", shownPanel != null ? shownPanel.getId() : View.NO_ID);
        if (currentDirectoryUri != null) {
            outState.putString("currentDirectoryUri", currentDirectoryUri.toString());
        }
        if (currentFileUri != null) {
            outState.putString("currentFileUri", currentFileUri.toString());
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.INSTANCE.initTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        updateThemeColors();

        fileVM = new ViewModelProvider(this).get(FileVM.class);
        git = createGitActions();

        requestStoragePermissions();
        createRequiredFolders();

        codeView = CodeEditorController.setupCodeEditor(this);

        SshProfile.installAsDefault(this);
        setUpSidebar(savedInstanceState);
        setUpRightPanelTabs();

        CodeEditorController.DisableCodeEditor(this);

        NewFileController.setDisabled(this);
        NewFileController.newFileInitialization(this);
        OpenFileController.setDisabled(this);
        OpenFileController.openFileInitialization(this);
        OpenProjectController.setDisabled(this);
        OpenProjectController.openProjectInitialization(this);
        GitCloneController.setDisabled(this);
        GitCloneController.gitCloneInitialization(this);

        currentFileName = null;
        currentProjectPath = "";
        updateEditorTab();
        FilesController.createProjectsDirectory(this);

        boolean resumeSession = getIntent().getBooleanExtra("resume_session", false);
        boolean openFolderPicker = getIntent().getBooleanExtra("open_folder_picker", false);

        if (openFolderPicker) {
            getWindow().getDecorView().post(this::openDirectoryPicker);
        } else if (resumeSession) {
            SharedPreferences prefs = getSharedPreferences("app_session", MODE_PRIVATE);
            String lastProj = prefs.getString("last_project_path", null);
            String lastDirUri = prefs.getString("last_directory_uri", null);
            if (lastDirUri != null) {
                try {
                    openDirectoryFromUri(Uri.parse(lastDirUri));
                } catch (Exception ignored) {}
            } else if (lastProj != null && !lastProj.isEmpty()) {
                try {
                    setCurrentProjectPath(lastProj);
                } catch (Exception ignored) {}
            } else {
                try {
                    setCurrentProjectPath("");
                } catch (Exception ignored) {}
            }
        } else {
            if (savedInstanceState != null) {
                currentProjectPath = savedInstanceState.getString("currentProjectPath");
                String fileName = savedInstanceState.getString("currentFileName");
                String dirUriStr = savedInstanceState.getString("currentDirectoryUri");
                String fileUriStr = savedInstanceState.getString("currentFileUri");
                if (dirUriStr != null) {
                    currentDirectoryUri = Uri.parse(dirUriStr);
                    DocumentFile docFile = DocumentFile.fromTreeUri(this, currentDirectoryUri);
                    if (docFile != null) {
                        DirectoryTreeController.setEnabledForDocumentFile(this, docFile);
                    }
                } else if (currentProjectPath != null && !currentProjectPath.isEmpty()) {
                    try {
                        setCurrentProjectPath(currentProjectPath);
                    } catch (Exception ignored) {}
                } else {
                    try {
                        setCurrentProjectPath("");
                    } catch (Exception ignored) {}
                }
                if (fileUriStr != null) {
                    openFileFromUri(Uri.parse(fileUriStr));
                } else if (fileName != null) {
                    try {
                        setCurrentFileName(fileName);
                    } catch (Exception ignored) {}
                }
            } else {
                try {
                    setCurrentProjectPath("");
                } catch (Exception ignored) {}
            }
        }

        onProjectChanged();
        // A command may have run git, or changed files.
        TerminalPanelHost.onCommandFinished(this, git::refresh);
        if (savedInstanceState != null && savedInstanceState.getBoolean("terminalShown")) {
            showTerminal();
        }
    }

    private void setUpSidebar(@Nullable Bundle savedInstanceState) {
        sidePanel = findViewById(R.id.SidePanel);
        panelsByIcon.put(findViewById(R.id.explorer_toggle), findViewById(R.id.ExplorerLayout));
        panelsByIcon.put(findViewById(R.id.termux_toggle), findViewById(R.id.termuxBar));
        panelsByIcon.put(findViewById(R.id.file_toggle), findViewById(R.id.fileBar));
        panelsByIcon.put(findViewById(R.id.github_toggle), findViewById(R.id.githubBar));
        panelsByIcon.put(findViewById(R.id.settings_toggle), findViewById(R.id.settingsBar));
        for (View icon : panelsByIcon.keySet()) {
            View panel = panelsByIcon.get(icon);
            icon.setOnClickListener(v -> showPanel(panel == shownPanel ? null : panel));
        }

        int savedPanelId = savedInstanceState != null
                ? savedInstanceState.getInt("shownPanel", R.id.ExplorerLayout)
                : R.id.ExplorerLayout;
        showPanel(savedPanelId == View.NO_ID ? null : findViewById(savedPanelId));
    }

    /** Shows only {@code panel} in the side panel, or collapses the side panel when it's null. */
    public void showPanel(@Nullable View panel) {
        for (View icon : panelsByIcon.keySet()) {
            View each = panelsByIcon.get(icon);
            each.setVisibility(each == panel ? View.VISIBLE : View.GONE);
            icon.setSelected(each == panel);
        }
        sidePanel.setVisibility(panel != null ? View.VISIBLE : View.GONE);
        shownPanel = panel;
        // Typing should go on in the editor; a panel's text field takes focus when it's tapped.
        if (!terminalShown) codeView.requestFocus();
        // The Git panel should show the editor's edits, as the terminal does.
        if (panel != null && panel.getId() == R.id.githubBar) saveOpenFile(false, git::refresh);
    }

    private void setUpRightPanelTabs() {
        editorTab = findViewById(R.id.editor_tab);
        terminalTab = findViewById(R.id.terminal_tab);
        diffTabGroup = findViewById(R.id.diff_tab_group);
        diffTab = findViewById(R.id.diff_tab);
        editorTab.setOnClickListener(v -> showEditor());
        terminalTab.setOnClickListener(v -> showTerminal());
        diffTab.setOnClickListener(v -> selectDiff());
        findViewById(R.id.diff_open_file).setOnClickListener(v -> openDiffFile());
        findViewById(R.id.diff_refresh).setOnClickListener(v -> {
            if (shownDiff != null) openDiff(shownDiff.getRow());
        });
        findViewById(R.id.diff_close).setOnClickListener(v -> closeDiff());
        editorTab.setSelected(true);
    }

    /** Opens the diff tab for a row of the Git panel, replacing the diff shown before. */
    public void openDiff(GitRow.File row) {
        git.openDiff(row, this::showDiff);
    }

    private void showDiff(GitDiff diff) {
        shownDiff = diff;
        diffTab.setText(diff.getTitle());
        diffTabGroup.setVisibility(View.VISIBLE);
        selectDiff();
    }

    /** Shows the diff tab's diff in the editor's place; the editor keeps its text and undo. */
    private void selectDiff() {
        if (shownDiff == null) return;
        hideTerminal();
        codeView.setVisibility(View.VISIBLE);
        String message = shownDiff.getMessage();
        codeView.evaluateJavascript("showDiff(" + JSONObject.quote(base64(shownDiff.getOriginal())) + ", "
                + JSONObject.quote(base64(shownDiff.getModified())) + ", "
                + JSONObject.quote(shownDiff.getExtension()) + ", "
                + (message != null ? JSONObject.quote(message) : "null") + ");", null);
        diffSelected = true;
        codeView.requestFocus();
        diffTab.setSelected(true);
        editorTab.setSelected(false);
        terminalTab.setSelected(false);
    }

    private static String base64(String text) {
        return Base64.encodeToString(text.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    private void hideDiff() {
        if (!diffSelected) return;
        codeView.evaluateJavascript("hideDiff();", null);
        diffSelected = false;
        diffTab.setSelected(false);
    }

    private void closeDiff() {
        boolean wasShown = diffSelected;
        hideDiff();
        shownDiff = null;
        diffTabGroup.setVisibility(View.GONE);
        if (wasShown) showEditor();
    }

    /** Opens the diffed file in the editor. */
    private void openDiffFile() {
        if (shownDiff == null) return;
        String relPath = shownDiff.getProjectPath();
        if (relPath == null) {
            Toast.makeText(this, "The file is outside the open project.", Toast.LENGTH_LONG).show();
            return;
        }
        if (isPickedFolderOpen()) {
            DocumentFile doc = DocumentFile.fromTreeUri(this, currentDirectoryUri);
            for (String name : relPath.split("/")) {
                if (doc == null) break;
                doc = doc.findFile(name);
            }
            if (doc != null && doc.isFile()) {
                openFileFromUri(doc.getUri());
                return;
            }
        } else {
            File projectDir = FilesController.getFileByPath(currentProjectPath, this);
            File file = projectDir != null ? new File(projectDir, relPath) : null;
            if (file != null && file.isFile()) {
                try {
                    setCurrentFileName(getFilesDir().toPath().relativize(file.toPath()).toString());
                    return;
                } catch (Exception e) {
                    Log.e("MainActivity", "Error opening " + file, e);
                }
            }
        }
        Toast.makeText(this, relPath + " isn't in the working tree.", Toast.LENGTH_LONG).show();
    }

    private void updateEditorTab() {
        if (currentFileName == null) {
            editorTab.setText(R.string.no_file);
            return;
        }
        // Files under the app's files dir are named by their relative path.
        editorTab.setText(new File(currentFileName).getName());
    }

    public boolean isTerminalShown() {
        return terminalShown;
    }

    /** Shows the terminal in place of the editor. The editor is only hidden, so it keeps its state. */
    public void showTerminal() {
        // Commands run in the terminal should see the edits.
        saveOpenFile(false);
        hideDiff();
        if (terminalView == null) {
            terminalView = TerminalPanelHost.create(this, this::openTermuxConnection);
            FrameLayout container = findViewById(R.id.CodeTextLayout);
            container.addView(terminalView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        codeView.setVisibility(View.GONE);
        terminalView.setVisibility(View.VISIBLE);
        terminalShown = true;
        terminalTab.setSelected(true);
        editorTab.setSelected(false);
    }

    public void showEditor() {
        hideTerminal();
        hideDiff();
        codeView.setVisibility(View.VISIBLE);
        // Hiding it for the terminal took its focus.
        codeView.requestFocus();
        editorTab.setSelected(true);
    }

    private void hideTerminal() {
        if (terminalView != null && terminalView.getVisibility() == View.VISIBLE) {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) imm.hideSoftInputFromWindow(terminalView.getWindowToken(), 0);
            terminalView.clearFocus();
            terminalView.setVisibility(View.GONE);
        }
        terminalShown = false;
        terminalTab.setSelected(false);
    }

    public void openTermuxConnection() {
        showPanel(findViewById(R.id.termuxBar));
    }

    private void onProjectChanged() {
        // Only a folder from the system picker has a path Termux could open.
        TerminalPanelHost.setProjectDirectory(this, isPickedFolderOpen() ? currentDirectoryUri : null);
        // The old project's marks don't belong to the new one.
        DirectoryTreeController.setMarks(this, Collections.emptyMap());
        git.refresh();
    }

    protected void disableMainLayout(){
        canBeEnabled = new HashMap<>();
        disableLayout(this.findViewById(R.id.subMainLayout));
    }

    private void disableLayout(ViewGroup layout){
        if(layout.isEnabled()) canBeEnabled.put(layout, true);
        layout.setEnabled(false);
        layout.setAlpha(0.9F);
        for (int i = 0; i < layout.getChildCount(); i++) {
            View child = layout.getChildAt(i);
            if(child.isEnabled()) canBeEnabled.put(child, true);
            child.setEnabled(false);
            child.setAlpha(0.9F);
            if (child instanceof ViewGroup) {
                disableLayout((ViewGroup) child);
            }
        }
    }

    protected void enableMainLayout(){
        enableLayout(this.findViewById(R.id.subMainLayout));
    }

    private void enableLayout(ViewGroup layout){
        if(Boolean.TRUE.equals(canBeEnabled.get(layout))) {
            layout.setEnabled(true);
            layout.setAlpha(1f);
        }
        for (int i = 0; i < layout.getChildCount(); i++) {
            View child = layout.getChildAt(i);
            if(Boolean.TRUE.equals(canBeEnabled.get(child))) {
                child.setEnabled(true);
                child.setAlpha(1f);
            }
            if (child instanceof ViewGroup) {
                enableLayout((ViewGroup) child);
            }
        }
    }

    private void createRequiredFolders() {
        File localFilesFolder = new File(getFilesDir(), "Local Files");
        File projectsFolder = new File(getFilesDir(), "Projects");

        if (!localFilesFolder.exists()) {
            if (!localFilesFolder.mkdir()) {
                Log.e("MainActivity", "Failed to create Local Files folder");
            }
        }
        if (!projectsFolder.exists()) {
            if (!projectsFolder.mkdir()) {
                Log.e("MainActivity", "Failed to create Projects folder");
            }
        }
    }

    protected boolean getEditorEnabled(){
        return currentFileName != null;
    }

    /** Opens a file under the app's files dir, or closes the open file when {@code fileName} is null. */
    public void setCurrentFileName(String fileName) throws Exception{
        if (fileName == null) {
            saveOpenFile(false);
            currentFileUri = null;
            currentFileName = null;
            savedContent = null;
            updateEditorTab();
            CodeEditorController.DisableCodeEditor(this);
            return;
        }
        if (currentFileUri == null && fileName.equals(currentFileName)) {
            // Reloading it from disk would discard unsaved edits.
            CodeEditorController.EnableCodeEditor(this);
            return;
        }
        String content = FilesController.getFilesInside(fileName, this);
        saveOpenFile(false);
        showFile(null, fileName, content);
    }

    public void setCurrentProjectPath(String projectPath) throws Exception{
        currentProjectPath = projectPath;
        DirectoryTreeController.setEnabled(this);
        saveSessionToPrefs();
        onProjectChanged();
    }

    public String getCurrentFileName(){
        return currentFileName;
    }
    
    public String getCurrentProjectPath(){
        return currentProjectPath;
    }
}
