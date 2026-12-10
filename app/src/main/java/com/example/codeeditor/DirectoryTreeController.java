package com.example.codeeditor;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.documentfile.provider.DocumentFile;

import com.example.codeeditor.git.TreeMark;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class DirectoryTreeController {

    private static final Map<String, Boolean> directoryColapsed = new HashMap<>();
    private static final Map<String, Long> lastClickTimes = new HashMap<>();
    /** Git's marks for the shown project, by path relative to it. */
    private static Map<String, TreeMark> marks = Collections.emptyMap();

    /** Git's own folder: thousands of object files that mustn't be edited by hand. */
    public static boolean isShown(String name) {
        return !".git".equals(name);
    }

    /** Shows the marks on the entries already in the tree, and on those built later. */
    public static void setMarks(MainActivity mainScreen, Map<String, TreeMark> newMarks) {
        marks = newMarks;
        LinearLayout scroller = mainScreen.findViewById(R.id.ExplorerScrollLayout);
        for (int i = 0; i < scroller.getChildCount(); i++) {
            View entry = scroller.getChildAt(i);
            if (entry instanceof Button && entry.getTag(R.id.tree_rel_path) != null) decorate((Button) entry, mainScreen);
        }
    }

    /** {@code relPath} is relative to the project folder, empty for the folder itself. */
    private static String childPath(String relPath, String name) {
        return relPath.isEmpty() ? name : relPath + "/" + name;
    }

    /** Colours the entry by its Git status and puts the status letter at its end, or shows it as unchanged. */
    private static void decorate(Button button, MainActivity mainScreen) {
        String relPath = (String) button.getTag(R.id.tree_rel_path);
        boolean directory = button.getTag(R.id.tree_is_directory) != null;
        TreeMark mark = marks.get(relPath);
        if (mark == null) {
            button.setTextColor(getThemeColor(mainScreen, directory
                    ? androidx.appcompat.R.attr.colorPrimary
                    : com.google.android.material.R.attr.colorOnSurface));
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null);
            button.setContentDescription(null);
            return;
        }
        int color = GitColors.of(mainScreen, mark.getColor());
        button.setTextColor(color);
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(
                null, null, new LetterDrawable(mark.getLetter(), color, button.getTextSize()), null);
        String name = relPath.substring(relPath.lastIndexOf('/') + 1);
        button.setContentDescription(name + ", " + mark.getDescription());
    }

    private static void tag(Button button, String relPath, boolean directory, MainActivity mainScreen) {
        button.setTag(R.id.tree_rel_path, relPath);
        button.setTag(R.id.tree_is_directory, directory ? Boolean.TRUE : null);
        decorate(button, mainScreen);
    }

    private static int getThemeColor(Context context, int attrId) {
        TypedValue tv = new TypedValue();
        if (context.getTheme().resolveAttribute(attrId, tv, true)) {
            return tv.data;
        }
        return context.getColor(android.R.color.white);
    }

    private static void generateTreeButtons(File currentFile, int depth, String relPath, MainActivity mainScreen){
        if (currentFile == null) return;
        Button button = new Button(mainScreen);
        String repeated = new String(new char[depth]).replace("\0", "   ");
        String prefix = currentFile.isDirectory() ? "📁 " : "";
        button.setText(repeated + prefix + currentFile.getName());
        button.setBackground(mainScreen.getDrawable(R.drawable.transperent));

        tag(button, relPath, currentFile.isDirectory(), mainScreen);

        button.setGravity(Gravity.LEFT);
        button.setAllCaps(false);
        String pathKey = currentFile.getAbsolutePath();
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if(currentFile.isDirectory()) {
                    boolean collapsed = Boolean.TRUE.equals(directoryColapsed.get(pathKey));
                    directoryColapsed.put(pathKey, !collapsed);
                    generateExplorerTree(mainScreen);
                }
                else{
                    long now = System.currentTimeMillis();
                    Long lastTime = lastClickTimes.get(pathKey);
                    if (lastTime != null && (now - lastTime) < 400) {
                        try {
                            String relPath = currentFile.getPath();
                            if (relPath.contains("files/")) {
                                relPath = relPath.substring(relPath.indexOf("files/") + 6);
                            }
                            mainScreen.setCurrentFileName(relPath);
                        } catch (Exception e) {
                            Toast.makeText(mainScreen, currentFile.getPath(), Toast.LENGTH_SHORT).show();
                        }
                        lastClickTimes.remove(pathKey);
                    } else {
                        lastClickTimes.put(pathKey, now);
                        Toast.makeText(mainScreen, "Double-click to open file", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });

        LinearLayout scroller = mainScreen.findViewById(R.id.ExplorerScrollLayout);
        scroller.addView(button);

        if(currentFile.isDirectory() && Boolean.TRUE.equals(directoryColapsed.get(pathKey))){
            File[] files = currentFile.listFiles();
            if (files != null) {
                Arrays.sort(files, (f1, f2) -> {
                    if (f1.isDirectory() && !f2.isDirectory()) return -1;
                    if (!f1.isDirectory() && f2.isDirectory()) return 1;
                    return f1.getName().compareToIgnoreCase(f2.getName());
                });
                for(File item: files){
                    if (isShown(item.getName())) {
                        generateTreeButtons(item, depth + 1, childPath(relPath, item.getName()), mainScreen);
                    }
                }
            }
        }
    }

    public static void generateTreeFromDocumentFile(DocumentFile currentDoc, int depth, String relPath, MainActivity mainScreen) {
        if (currentDoc == null) return;
        Button button = new Button(mainScreen);
        String repeated = new String(new char[depth]).replace("\0", "   ");
        String prefix = currentDoc.isDirectory() ? "📁 " : "";
        button.setText(repeated + prefix + currentDoc.getName());
        button.setBackground(mainScreen.getDrawable(R.drawable.transperent));

        tag(button, relPath, currentDoc.isDirectory(), mainScreen);

        button.setGravity(Gravity.LEFT);
        button.setAllCaps(false);
        String uriKey = currentDoc.getUri().toString();
        button.setOnClickListener(v -> {
            if (currentDoc.isDirectory()) {
                boolean collapsed = Boolean.TRUE.equals(directoryColapsed.get(uriKey));
                directoryColapsed.put(uriKey, !collapsed);
                refreshDocumentTree(mainScreen, currentDoc);
            } else {
                long now = System.currentTimeMillis();
                Long lastTime = lastClickTimes.get(uriKey);
                if (lastTime != null && (now - lastTime) < 400) {
                    mainScreen.openFileFromUri(currentDoc.getUri());
                    lastClickTimes.remove(uriKey);
                } else {
                    lastClickTimes.put(uriKey, now);
                    Toast.makeText(mainScreen, "Double-click to open file", Toast.LENGTH_SHORT).show();
                }
            }
        });

        LinearLayout scroller = mainScreen.findViewById(R.id.ExplorerScrollLayout);
        scroller.addView(button);

        if (currentDoc.isDirectory() && Boolean.TRUE.equals(directoryColapsed.get(uriKey))) {
            DocumentFile[] files = currentDoc.listFiles();
            if (files != null) {
                Arrays.sort(files, (f1, f2) -> {
                    if (f1.isDirectory() && !f2.isDirectory()) return -1;
                    if (!f1.isDirectory() && f2.isDirectory()) return 1;
                    return f1.getName().compareToIgnoreCase(f2.getName());
                });
                for (DocumentFile item : files) {
                    if (isShown(item.getName())) {
                        generateTreeFromDocumentFile(item, depth + 1, childPath(relPath, item.getName()), mainScreen);
                    }
                }
            }
        }
    }

    private static void refreshDocumentTree(MainActivity mainScreen, DocumentFile rootDoc) {
        LinearLayout scroller = mainScreen.findViewById(R.id.ExplorerScrollLayout);
        scroller.removeAllViews();
        DocumentFile parent = rootDoc;
        while (parent.getParentFile() != null) {
            parent = parent.getParentFile();
        }
        generateTreeFromDocumentFile(parent, 0, "", mainScreen);
    }

    private static void generateExplorerTree(MainActivity mainScreen){
        LinearLayout scroller = mainScreen.findViewById(R.id.ExplorerScrollLayout);
        scroller.removeAllViews();
        File directory = FilesController.getFileByPath(mainScreen.getCurrentProjectPath(), mainScreen);
        if (directory == null) {
            directory = mainScreen.getFilesDir();
        }
        generateTreeButtons(directory, 0, "", mainScreen);
    }

    // The tree's visibility belongs to MainActivity.showPanel.
    public static void setEnabled(MainActivity mainScreen){
        mainScreen.findViewById(R.id.ExplorerLayout).setEnabled(true);
        generateExplorerTree(mainScreen);
    }

    public static void setEnabledForDocumentFile(MainActivity mainScreen, DocumentFile docFile) {
        mainScreen.findViewById(R.id.ExplorerLayout).setEnabled(true);
        refreshDocumentTree(mainScreen, docFile);
    }

    public static void setDisabled(MainActivity mainScreen){
        mainScreen.findViewById(R.id.ExplorerLayout).setEnabled(false);
        generateExplorerTree(mainScreen);
    }
}
