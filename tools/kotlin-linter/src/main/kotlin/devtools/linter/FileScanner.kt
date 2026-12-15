package devtools.linter

import java.io.File
import java.nio.file.Path

object FileScanner {
    private const val PARALLEL_DIR_THRESHOLD: Int = 2

    /**
     * Discovers matching files directly as [File] instances without `File -> Path -> File` conversion.
     *
     * @param roots Files or directories to traverse.
     * @param suffixes Allowed filename suffixes (for example `.kt` and `.kts`).
     * @param excludedDirectories Directory names skipped during recursive traversal.
     * @return Deterministic, deduplicated list of normalized [File] handles.
     * @see KotlinLinterEngine
     */
    internal fun discoverRawFiles(
        roots: List<Path>,
        suffixes: Set<String>,
        excludedDirectories: Set<String>
    ): List<File> {
        if (roots.size == 1)
            return discoverSingleRoot(roots[0], suffixes, excludedDirectories)

        val seen = LinkedHashSet<String>()
        val discovered = ArrayList<File>()
        for (root in roots)
            collectRootInto(root, suffixes, excludedDirectories, seen, discovered)
        discovered.sortBy(File::getPath)
        return discovered
    }

    private fun collectRootInto(
        root: Path,
        suffixes: Set<String>,
        excludedDirectories: Set<String>,
        seen: MutableSet<String>,
        discovered: MutableList<File>
    ) {
        val file = root.toAbsolutePath().normalize().toFile()
        if (file.isFile) {
            if (hasSuffix(file.name, suffixes) && seen.add(file.path))
                discovered.add(file)
            return
        }
        if (!file.isDirectory)
            return

        for (found in walkRootDirectory(file, suffixes, excludedDirectories)) {
            if (seen.add(found.path))
                discovered.add(found)
        }
    }

    /**
     * Builds a normalized slash-terminated directory prefix for fast relative path slicing.
     *
     * @param baseDirectory Optional base directory for relative display paths.
     * @return Prefix string ending with `/` (or null if [baseDirectory] is null).
     * @see formatDisplayPath
     */
    fun buildBasePrefix(baseDirectory: Path?): String? {
        if (baseDirectory == null)
            return null
        val normalized = baseDirectory.toAbsolutePath().normalize().toString().replace('\\', '/')
        return if (normalized.endsWith('/'))
            normalized
        else
            "$normalized/"
    }

    /**
     * Renders [file] relative to [basePrefix] using forward slashes when nested inside it.
     *
     * @param file Normalized [File] to format.
     * @param basePrefix Optional normalized prefix returned by [buildBasePrefix].
     * @return Relative slash-separated path, or the absolute path string when outside [basePrefix].
     * @see KotlinLinterEngine
     */
    fun formatDisplayPath(file: File, basePrefix: String?): String {
        val raw = file.path
        val normalized = if (File.separatorChar == '/')
            raw
        else
            raw.replace('\\', '/')
        if (basePrefix == null)
            return normalized

        return if (normalized.startsWith(basePrefix))
            normalized.substring(basePrefix.length)
        else
            normalized
    }

    private fun discoverSingleRoot(
        root: Path,
        suffixes: Set<String>,
        excludedDirectories: Set<String>
    ): List<File> {
        val file = root.toAbsolutePath().normalize().toFile()
        if (file.isFile) {
            return if (hasSuffix(file.name, suffixes))
                listOf(file)
            else
                emptyList()
        }
        if (!file.isDirectory)
            return emptyList()

        return walkRootDirectory(file, suffixes, excludedDirectories)
    }

    private fun walkRootDirectory(
        root: File,
        suffixes: Set<String>,
        excludedDirectories: Set<String>
    ): ArrayList<File> {
        val names = root.list() ?: return ArrayList(0)
        val discovered = ArrayList<File>()
        val subDirectories = ArrayList<File>(names.size)

        for (name in names) {
            if (name in excludedDirectories)
                continue
            val entry = File(root, name)
            if (hasSuffix(name, suffixes)) {
                discovered.add(entry)
            } else if (entry.isDirectory) {
                subDirectories.add(entry)
            }
        }
        discovered.sortBy(File::getName)

        if (subDirectories.isEmpty())
            return discovered

        subDirectories.sortBy(File::getName)
        val nestedGroups = if (subDirectories.size < PARALLEL_DIR_THRESHOLD) {
            subDirectories.map { dir -> collectSubtreeFiles(dir, suffixes, excludedDirectories) }
        } else {
            subDirectories.parallelStream()
                .map { dir -> collectSubtreeFiles(dir, suffixes, excludedDirectories) }
                .toList()
        }

        var totalSize = discovered.size
        for (group in nestedGroups)
            totalSize += group.size
        discovered.ensureCapacity(totalSize)
        for (group in nestedGroups)
            discovered.addAll(group)
        return discovered
    }

    private fun collectSubtreeFiles(
        root: File,
        suffixes: Set<String>,
        excludedDirectories: Set<String>
    ): List<File> {
        val collected = ArrayList<File>()
        walkDirectoryRecursive(root, suffixes, excludedDirectories, collected)
        collected.sortBy(File::getPath)
        return collected
    }

    private fun walkDirectoryRecursive(
        directory: File,
        suffixes: Set<String>,
        excludedDirectories: Set<String>,
        collected: MutableList<File>
    ) {
        val names = directory.list() ?: return
        for (name in names) {
            if (name in excludedDirectories)
                continue
            if (hasSuffix(name, suffixes)) {
                collected.add(File(directory, name))
            } else {
                val entry = File(directory, name)
                if (entry.isDirectory)
                    walkDirectoryRecursive(entry, suffixes, excludedDirectories, collected)
            }
        }
    }

    private fun hasSuffix(name: String, suffixes: Set<String>): Boolean {
        for (suffix in suffixes) {
            if (name.endsWith(suffix))
                return true
        }
        return false
    }
}
