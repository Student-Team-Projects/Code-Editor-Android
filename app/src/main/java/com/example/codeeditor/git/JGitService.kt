package com.example.codeeditor.git

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.storage.file.FileBasedConfig
import org.eclipse.jgit.storage.file.FileRepositoryBuilder
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import org.eclipse.jgit.transport.URIish
import org.eclipse.jgit.treewalk.TreeWalk
import org.eclipse.jgit.util.FS
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/** Git through JGit, for folders the app can open as files: shared storage (with all-files access) and its own files. */
class JGitService(private val projectDir: File, private val ceiling: File? = null) : GitService {

    override suspend fun init() = io<Unit>("init") {
        if (!projectDir.isDirectory) throw GitException("The project folder doesn't exist: $projectDir")
        Git.init().setDirectory(projectDir).call().close()
    }

    override suspend fun status(): GitStatus = io("status") {
        val git = open() ?: return@io GitStatus.NOT_A_REPO
        git.use {
            val s = it.status().call()
            val conflicts = s.conflicting
            fun changes(paths: Set<String>, kind: ChangeKind) = paths.filter { p -> p !in conflicts }.map { p -> FileChange(p, kind) }
            val staged = changes(s.added, ChangeKind.ADDED) + changes(s.changed, ChangeKind.MODIFIED) +
                changes(s.removed, ChangeKind.DELETED)
            val unstaged = changes(s.modified, ChangeKind.MODIFIED) + changes(s.missing, ChangeKind.DELETED) +
                changes(s.untracked, ChangeKind.UNTRACKED) + conflicts.map { p -> FileChange(p, ChangeKind.CONFLICT) }
            GitStatus(
                true, it.repository.workTree.path, staged.sortedBy { c -> c.path }, unstaged.sortedBy { c -> c.path },
                branch = it.repository.branch?.let { b -> if (ObjectId.isId(b)) b.take(SHORT_ID) else b },
            )
        }
    }

    override suspend fun add(paths: List<String>) = io<Unit>("add") {
        if (paths.isEmpty()) return@io
        requireRepo().use { git ->
            val (present, deleted) = paths.partition { File(git.repository.workTree, it).exists() }
            if (present.isNotEmpty()) git.add().apply { present.forEach { addFilepattern(it) } }.call()
            if (deleted.isNotEmpty()) git.rm().setCached(true).apply { deleted.forEach { addFilepattern(it) } }.call()
        }
    }

    override suspend fun addAll() = io<Unit>("add all") {
        requireRepo().use { git ->
            git.add().addFilepattern(".").call()
            // A second pass stages deletions.
            git.add().addFilepattern(".").setUpdate(true).call()
        }
    }

    override suspend fun unstage(paths: List<String>) = io<Unit>("unstage") {
        if (paths.isEmpty()) return@io
        requireRepo().use { git ->
            if (git.repository.resolve(Constants.HEAD) == null) {
                // Before the first commit, everything staged is new: unstaging takes it out of the index.
                git.rm().setCached(true).apply { paths.forEach { addFilepattern(it) } }.call()
            } else {
                git.reset().apply { paths.forEach { addPath(it) } }.call()
            }
        }
    }

    override suspend fun restore(paths: List<String>) = io<Unit>("restore") {
        if (paths.isEmpty()) return@io
        // Without a start point, checkout copies the index's version.
        requireRepo().use { git -> git.checkout().addPaths(paths).call() }
    }

    override suspend fun deleteUntracked(paths: List<String>) = io<Unit>("delete") {
        if (paths.isEmpty()) return@io
        requireRepo().use { git ->
            val untracked = git.status().apply { paths.forEach { addPath(it) } }.call().untracked
            paths.firstOrNull { it !in untracked }?.let { throw GitException("$it is tracked by Git, so it isn't deleted.") }
            paths.forEach { path ->
                val file = File(git.repository.workTree, path)
                if (!file.delete()) throw GitException("Couldn't delete $path")
            }
        }
    }

    override suspend fun readBlob(path: String, side: DiffSide, limit: Int): ByteArray? = io("read") {
        requireRepo().use { git ->
            val repo = git.repository
            when (side) {
                DiffSide.WORKTREE -> File(repo.workTree, path).takeIf { it.isFile }?.inputStream()?.use { it.readUpTo(limit) }
                DiffSide.INDEX -> repo.readDirCache().getEntry(path)?.objectId?.let { repo.readBlob(it, limit) }
                DiffSide.HEAD -> {
                    val tree = repo.resolve("HEAD^{tree}") ?: return@io null // no commit yet
                    TreeWalk.forPath(repo, path, tree)?.use { repo.readBlob(it.getObjectId(0), limit) }
                }
            }
        }
    }

    private fun Repository.readBlob(id: ObjectId, limit: Int) = open(id, Constants.OBJ_BLOB).openStream().use { it.readUpTo(limit) }

    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        while (out.size() < limit) {
            val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    override suspend fun commit(message: String, fallbackAuthor: GitAuthor) = io<Unit>("commit") {
        requireRepo().use { git ->
            // Only the repository's own config: the app has no user-level git config, and tests mustn't see the developer's.
            val config = FileBasedConfig(File(git.repository.directory, "config"), FS.DETECTED).apply { load() }
            val author = GitAuthor(
                config.getString("user", null, "name") ?: fallbackAuthor.name,
                config.getString("user", null, "email") ?: fallbackAuthor.email,
            )
            git.commit()
                .setMessage(message)
                .setAuthor(author.name, author.email)
                .setCommitter(author.name, author.email)
                .setSign(false) // the app has no signing key, whatever a user-level config asks for
                .call()
            Unit
        }
    }

    override suspend fun log(limit: Int): List<GitLogCommit> = io("log") {
        val git = open() ?: return@io emptyList()
        git.use {
            val repo = it.repository
            val head = repo.resolve(Constants.HEAD) ?: return@io emptyList()

            val allRefs = try {
                repo.refDatabase.refs.groupBy { r -> r.objectId?.name }
            } catch (e: Exception) {
                emptyMap()
            }

            val revList = try {
                it.log().add(head).setMaxCount(limit).call().toList()
            } catch (e: Exception) {
                emptyList()
            }

            val colorsHex = listOf("#4FC3F7", "#81C784", "#FFB74D", "#BA68C8", "#FF8A65", "#4DD0E1", "#AED581", "#F48FB1")
            val colorsInt = listOf(
                0xFF4FC3F7.toInt(),
                0xFF81C784.toInt(),
                0xFFFFB74D.toInt(),
                0xFFBA68C8.toInt(),
                0xFFFF8A65.toInt(),
                0xFF4DD0E1.toInt(),
                0xFFAED581.toInt(),
                0xFFF48FB1.toInt()
            )
            data class Lane(var hash: String, val colorIdx: Int)
            val activeLanes = mutableListOf<Lane>()
            var nextColorIdx = 0
            val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())

            revList.map { rev ->
                val refNames = allRefs[rev.id.name]?.map { ref ->
                    Repository.shortenRefName(ref.name)
                } ?: emptyList()

                val shortHash = rev.name.take(SHORT_ID)
                val parents = rev.parents.map { p -> p.name.take(SHORT_ID) }

                // 1. Find or assign lane for this commit
                var laneIdx = activeLanes.indexOfFirst { l -> l.hash == shortHash }
                if (laneIdx == -1) {
                    laneIdx = activeLanes.indexOfFirst { l -> l.hash.isEmpty() }
                    if (laneIdx == -1) {
                        laneIdx = activeLanes.size
                        activeLanes.add(Lane(shortHash, nextColorIdx++))
                    } else {
                        activeLanes[laneIdx] = Lane(shortHash, nextColorIdx++)
                    }
                }

                val commitCol = laneIdx
                val commitColorHex = colorsHex[activeLanes[laneIdx].colorIdx % colorsHex.size]
                val commitColorInt = colorsInt[activeLanes[laneIdx].colorIdx % colorsInt.size]
                val segments = mutableListOf<GitGraphSegment>()

                // 2. Incoming lines from top (Y=0 to centerY)
                activeLanes.indices.forEach { k ->
                    val lane = activeLanes[k]
                    if (lane.hash.isNotEmpty()) {
                        val colorH = colorsHex[lane.colorIdx % colorsHex.size]
                        val colorI = colorsInt[lane.colorIdx % colorsInt.size]
                        segments.add(GitGraphSegment(k, k, colorH, colorI, isTopHalf = true))
                    }
                }

                // 3. Process parents for outgoing lines
                if (parents.isEmpty()) {
                    // Root commit: branch ends here!
                    activeLanes[commitCol].hash = ""
                } else {
                    // Primary parent inherits this column
                    activeLanes[commitCol].hash = parents[0]

                    // Secondary parents (merges) get new or existing columns
                    for (i in 1 until parents.size) {
                        val pHash = parents[i]
                        var pLane = activeLanes.indexOfFirst { l -> l.hash == pHash }
                        if (pLane == -1) {
                            pLane = activeLanes.indexOfFirst { l -> l.hash.isEmpty() }
                            if (pLane == -1) {
                                pLane = activeLanes.size
                                activeLanes.add(Lane(pHash, nextColorIdx++))
                            } else {
                                activeLanes[pLane] = Lane(pHash, nextColorIdx++)
                            }
                        }
                    }
                }

                // 4. Outgoing lines to bottom (centerY to Y=height)
                activeLanes.indices.forEach { k ->
                    val lane = activeLanes[k]
                    if (lane.hash.isNotEmpty()) {
                        val colorH = colorsHex[lane.colorIdx % colorsHex.size]
                        val colorI = colorsInt[lane.colorIdx % colorsInt.size]
                        if (k == commitCol && parents.size > 1) {
                            parents.forEach { pHash ->
                                val pLane = activeLanes.indexOfFirst { l -> l.hash == pHash }
                                if (pLane != -1) {
                                    val pColorH = colorsHex[activeLanes[pLane].colorIdx % colorsHex.size]
                                    val pColorI = colorsInt[activeLanes[pLane].colorIdx % colorsInt.size]
                                    segments.add(GitGraphSegment(commitCol, pLane, pColorH, pColorI, isTopHalf = false))
                                }
                            }
                        } else {
                            segments.add(GitGraphSegment(k, k, colorH, colorI, isTopHalf = false))
                        }
                    }
                }

                // Trim trailing empty lanes
                while (activeLanes.isNotEmpty() && activeLanes.last().hash.isEmpty()) {
                    activeLanes.removeAt(activeLanes.size - 1)
                }

                GitLogCommit(
                    hash = shortHash,
                    fullHash = rev.name,
                    message = rev.shortMessage ?: "",
                    author = rev.authorIdent?.name ?: "Unknown",
                    date = dateFormat.format(rev.authorIdent?.`when` ?: java.util.Date()),
                    parentHashes = parents,
                    refs = refNames,
                    columnIndex = commitCol,
                    branchColorHex = commitColorHex,
                    branchColorInt = commitColorInt,
                    graphSegments = segments.distinct()
                )
            }
        }
    }

    /** Needs the network, so only this backend has it, and it isn't part of [GitService]. */
    suspend fun push(username: String?, password: String?) = io<Unit>("push") {
        requireRepo().use { git ->
            if (git.repository.remoteNames.isEmpty()) throw GitException("No remote configured. Add a remote first.")
            val push = git.push()
            if (!username.isNullOrEmpty() && !password.isNullOrEmpty()) {
                push.setCredentialsProvider(UsernamePasswordCredentialsProvider(username, password))
            }
            try {
                push.call()
            } catch (e: Exception) {
                if (e.message?.contains("not authorized") == true) throw GitException("Authentication failed. Check username/token.", e)
                throw e
            }
            Unit
        }
    }

    suspend fun addRemote(name: String, url: String) = io<Unit>("add remote") {
        requireRepo().use { git ->
            if (name in git.repository.remoteNames) throw GitException("Remote '$name' already exists.")
            git.remoteAdd().setName(name).setUri(URIish(url)).call()
            Unit
        }
    }

    private fun open(): Git? {
        val builder = FileRepositoryBuilder()
        if (ceiling != null) builder.addCeilingDirectory(ceiling)
        // findGitDir walks up from the project, so a project inside a repository uses that repository.
        builder.findGitDir(projectDir)
        if (builder.gitDir == null) return null
        return Git(builder.setMustExist(true).build())
    }

    private fun requireRepo(): Git = open() ?: throw GitException(NOT_A_REPO)

    /** Runs [block] on the IO dispatcher and turns JGit's errors into [GitException]s. */
    private suspend fun <T> io(action: String, block: () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: GitException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw GitException("Git $action failed: ${e.message ?: e.javaClass.simpleName}", e)
        }
    }

    companion object {
        const val NOT_A_REPO = "Not a Git repository. Use init first."
        private const val SHORT_ID = 7
        private const val BUFFER_SIZE = 8192
    }
}
