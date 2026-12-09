package com.example.codeeditor;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.Menu;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.codeeditor.git.ChangeKind;
import com.example.codeeditor.git.GitActions;
import com.example.codeeditor.git.GitPanelState;
import com.example.codeeditor.git.GitRow;

/**
 * The Git side panel: the project's branch and change counts, a commit message box, and the staged and
 * unstaged changes with their actions. Push, remotes, clone and init are in the ⋯ menu.
 *
 * @param <T> generic content parameter
 */
public class GithubBar<T> extends MiddleBar<T> {

    private TextView summary;
    private EditText message;
    private Button commit;
    private Button initRepo;
    private Button btnGitClone;
    private Button btnTabChanges;
    private Button btnTabLog;
    private RecyclerView listChanges;
    private RecyclerView listLog;
    private GitChangesAdapter changes;
    private com.example.codeeditor.git.GitLogAdapter logAdapter;
    private GitPanelState state;
    private boolean isLogTabActive = false;

    public GithubBar(@NonNull Context context) {
        super(context);
    }

    public GithubBar(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public GithubBar(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void init(Context context) {
        inflate(context, R.layout.github_bar, this);
        summary = findViewById(R.id.gitSummary);
        message = findViewById(R.id.gitCommitMessage);
        commit = findViewById(R.id.btnGitCommit);
        initRepo = findViewById(R.id.btnGitInit);
        btnGitClone = findViewById(R.id.btnGitClone);
        btnTabChanges = findViewById(R.id.btnTabChanges);
        btnTabLog = findViewById(R.id.btnTabLog);
        listChanges = findViewById(R.id.gitChanges);
        listLog = findViewById(R.id.gitLogList);

        listChanges.setLayoutManager(new LinearLayoutManager(context));
        listLog.setLayoutManager(new LinearLayoutManager(context));
        logAdapter = new com.example.codeeditor.git.GitLogAdapter();
        listLog.setAdapter(logAdapter);

        message.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateCommitButton();
            }
        });

        if (!(context instanceof MainActivity)) {
            changes = new GitChangesAdapter(new NoActions());
            listChanges.setAdapter(changes);
            show(new GitPanelState.Unavailable(GitActions.NO_PROJECT));
            return;
        }
        MainActivity main = (MainActivity) context;
        changes = new GitChangesAdapter(new GitChangesAdapter.Listener() {
            @Override public void stage(@NonNull GitRow.File row) { main.getGit().stage(row); }
            @Override public void unstage(@NonNull GitRow.File row) { main.getGit().unstage(row); }
            @Override public void discard(@NonNull GitRow.File row) { confirmDiscard(main, row); }
            @Override public void stageAll() { main.getGit().stageAll(); }
            @Override public void unstageAll() { main.getGit().unstageAll(); }
            @Override public void open(@NonNull GitRow.File row) { main.openDiff(row); }
        });
        listChanges.setAdapter(changes);

        btnTabChanges.setOnClickListener(v -> switchTab(main, false));
        btnTabLog.setOnClickListener(v -> switchTab(main, true));

        commit.setOnClickListener(v -> main.getGit().commit(message.getText().toString(), () -> message.setText("")));
        initRepo.setOnClickListener(v -> main.getGit().init());
        if (btnGitClone != null) {
            btnGitClone.setOnClickListener(v -> {
                main.disableMainLayout();
                GitCloneController.setEnabled(main);
            });
        }
        findViewById(R.id.btnGitMore).setOnClickListener(v -> showMore(main, v));
        show(new GitPanelState.Unavailable(GitActions.NO_PROJECT));
    }

    private void switchTab(MainActivity main, boolean logTab) {
        isLogTabActive = logTab;
        updateTabViews();
        if (logTab && main.getGit() != null) {
            main.getGit().fetchLog(commits -> main.runOnUiThread(() -> logAdapter.submitList(commits)));
        }
    }

    private void updateTabViews() {
        boolean repo = state instanceof GitPanelState.Repo;
        if (btnTabChanges != null && btnTabLog != null) {
            btnTabChanges.setAlpha(isLogTabActive ? 0.5f : 1.0f);
            btnTabLog.setAlpha(isLogTabActive ? 1.0f : 0.5f);
        }
        if (isLogTabActive) {
            message.setVisibility(GONE);
            commit.setVisibility(GONE);
            initRepo.setVisibility(GONE);
            if (btnGitClone != null) btnGitClone.setVisibility(GONE);
            listChanges.setVisibility(GONE);
            listLog.setVisibility(VISIBLE);
        } else {
            message.setVisibility(repo ? VISIBLE : GONE);
            commit.setVisibility(repo ? VISIBLE : GONE);
            initRepo.setVisibility(state == GitPanelState.NotARepo.INSTANCE ? VISIBLE : GONE);
            if (btnGitClone != null) btnGitClone.setVisibility(VISIBLE);
            listChanges.setVisibility(VISIBLE);
            listLog.setVisibility(GONE);
        }
    }

    /** Shows the project's Git state; the activity calls this after every refresh. */
    public void show(@NonNull GitPanelState state) {
        this.state = state;
        summary.setText(state.getSummary());
        changes.submit(state.getRows());
        updateTabViews();
        updateCommitButton();
    }

    private void updateCommitButton() {
        if (state != null) commit.setEnabled(state.canCommit(message.getText().toString()));
    }

    private void confirmDiscard(MainActivity main, GitRow.File row) {
        boolean untracked = row.getChange().getKind() == ChangeKind.UNTRACKED;
        String path = row.getChange().getPath();
        new AlertDialog.Builder(main)
                .setTitle(untracked ? "Delete " + path + "?" : "Discard changes to " + path + "?")
                .setMessage(untracked
                        ? "The file isn't tracked by Git, so it can't be brought back."
                        : "The file gets its staged version back. Unstaged changes are lost.")
                .setPositiveButton(untracked ? "Delete" : "Restore", (dialog, which) -> main.getGit().discard(row))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showMore(MainActivity main, View anchor) {
        PopupMenu menu = new PopupMenu(main, anchor);
        Menu items = menu.getMenu();
        boolean projectOpen = !(state instanceof GitPanelState.Unavailable);
        boolean repo = state instanceof GitPanelState.Repo;
        items.add(R.string.git_init).setEnabled(projectOpen).setOnMenuItemClickListener(i -> {
            main.getGit().init();
            return true;
        });
        items.add(R.string.git_push).setEnabled(repo).setOnMenuItemClickListener(i -> {
            main.gitPush();
            return true;
        });
        items.add(R.string.git_add_remote).setEnabled(repo).setOnMenuItemClickListener(i -> {
            main.gitAddRemote();
            return true;
        });
        // Clone makes a new project, so it needs none open.
        items.add(R.string.git_clone).setOnMenuItemClickListener(i -> {
            main.disableMainLayout();
            GitCloneController.setEnabled(main);
            return true;
        });
        menu.show();
    }

    /** For the layout editor's preview, which has no activity. */
    private static class NoActions implements GitChangesAdapter.Listener {
        @Override public void stage(@NonNull GitRow.File row) {}
        @Override public void unstage(@NonNull GitRow.File row) {}
        @Override public void discard(@NonNull GitRow.File row) {}
        @Override public void stageAll() {}
        @Override public void unstageAll() {}
        @Override public void open(@NonNull GitRow.File row) {}
    }
}
