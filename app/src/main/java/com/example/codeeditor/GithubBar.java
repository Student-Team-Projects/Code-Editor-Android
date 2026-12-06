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

    // Set in init(), which runs from the super constructor: initializers here would run after it and undo that.
    private TextView summary;
    private EditText message;
    private Button commit;
    private Button initRepo;
    private GitChangesAdapter changes;
    private GitPanelState state;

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
        RecyclerView list = findViewById(R.id.gitChanges);
        list.setLayoutManager(new LinearLayoutManager(context));

        message.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateCommitButton();
            }
        });

        if (!(context instanceof MainActivity)) {
            changes = new GitChangesAdapter(new NoActions());
            list.setAdapter(changes);
            show(new GitPanelState.Unavailable(GitActions.NO_PROJECT));
            return;
        }
        MainActivity main = (MainActivity) context;
        // The activity creates its GitActions after this view, so look them up on use.
        changes = new GitChangesAdapter(new GitChangesAdapter.Listener() {
            @Override public void stage(@NonNull GitRow.File row) { main.getGit().stage(row); }
            @Override public void unstage(@NonNull GitRow.File row) { main.getGit().unstage(row); }
            @Override public void discard(@NonNull GitRow.File row) { confirmDiscard(main, row); }
            @Override public void stageAll() { main.getGit().stageAll(); }
            @Override public void unstageAll() { main.getGit().unstageAll(); }
            @Override public void open(@NonNull GitRow.File row) { main.openDiff(row); }
        });
        list.setAdapter(changes);
        commit.setOnClickListener(v -> main.getGit().commit(message.getText().toString(), () -> message.setText("")));
        initRepo.setOnClickListener(v -> main.getGit().init());
        findViewById(R.id.btnGitMore).setOnClickListener(v -> showMore(main, v));
        show(new GitPanelState.Unavailable(GitActions.NO_PROJECT));
    }

    /** Shows the project's Git state; the activity calls this after every refresh. */
    public void show(@NonNull GitPanelState state) {
        this.state = state;
        summary.setText(state.getSummary());
        changes.submit(state.getRows());
        boolean repo = state instanceof GitPanelState.Repo;
        message.setVisibility(repo ? VISIBLE : GONE);
        commit.setVisibility(repo ? VISIBLE : GONE);
        initRepo.setVisibility(state == GitPanelState.NotARepo.INSTANCE ? VISIBLE : GONE);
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
