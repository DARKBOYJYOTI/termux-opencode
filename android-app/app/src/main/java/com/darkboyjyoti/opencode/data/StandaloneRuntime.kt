package com.darkboyjyoti.opencode.data

import android.content.Context
import android.os.Environment
import android.system.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class PackageBundle(
    val id: String,
    val title: String,
    val subtitle: String,
    val packages: List<String>,
    val defaultSelected: Boolean,
)

data class StandaloneEnvStatus(
    val isBootstrapped: Boolean = false,
    val isOpenCodeInstalled: Boolean = false,
    val openCodeVersion: String = "",
    val isStorageLinked: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val diskUsageMb: Long = 0L,
)

class StandaloneRuntime(private val context: Context) {

    companion object {
        private const val PROOT_DISTRO_RELEASES_API =
            "https://api.github.com/repos/termux/proot-distro/releases?per_page=30"
        private const val OPENCODE_LINUX_RELEASE_API =
            "https://api.github.com/repos/anomalyco/opencode/releases/latest"

        val DEFAULT_PACKAGE_BUNDLES = listOf(
            PackageBundle(
                id = "core_cli",
                title = "Core Dev & Search Tools",
                subtitle = "git, curl, ca-certificates, ripgrep, bat, fd-find, jq, grep, tree, unzip, openssh-client",
                packages = listOf(
                    "git", "curl", "ca-certificates", "ripgrep", "bat",
                    "fd-find", "jq", "grep", "tree", "unzip", "openssh-client",
                ),
                defaultSelected = true,
            ),
            PackageBundle(
                id = "python",
                title = "Python 3 Runtime",
                subtitle = "python3, python3-pip, python3-venv",
                packages = listOf("python3", "python3-pip", "python3-venv"),
                defaultSelected = false,
            ),
            PackageBundle(
                id = "nodejs",
                title = "Node.js & npm",
                subtitle = "nodejs, npm (for TypeScript, JS & MCP servers)",
                packages = listOf("nodejs", "npm"),
                defaultSelected = false,
            ),
        )
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(240, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile
    private var activeProcess: Process? = null
    @Volatile
    private var activeCall: okhttp3.Call? = null
    @Volatile
    private var cancelled = false

    fun cancelActiveOperation() {
        cancelled = true
        runCatching { activeCall?.cancel() }
        activeCall = null
        runCatching { activeProcess?.destroy() }
        runCatching { activeProcess?.destroyForcibly() }
        activeProcess = null
    }

    private fun checkNotCancelled() {
        if (cancelled) throw java.util.concurrent.CancellationException("Cancelled by user")
    }

    val rootfsDir: File get() = File(context.filesDir, "debian-rootfs")
    val homeDir: File get() = File(rootfsDir, "root")
    val tmpDir: File get() = File(context.cacheDir, "proot-tmp")

    private val nativeLibDir: File get() = File(context.applicationInfo.nativeLibraryDir)
    val prootBin: File get() = File(nativeLibDir, "libproot.so")
    val prootLoader: File get() = File(nativeLibDir, "libproot_loader.so")

    fun isProotAvailable(): Boolean = prootBin.exists() && prootLoader.exists()

    fun isBootstrapped(): Boolean =
        (File(rootfsDir, "bin/bash").exists() || File(rootfsDir, "usr/bin/bash").exists()) &&
            File(rootfsDir, "usr/bin/apt-get").exists()

    fun isOpenCodeInstalled(): Boolean =
        File(rootfsDir, "usr/local/bin/opencode").exists()

    fun isStorageLinked(): Boolean =
        File(homeDir, "storage/shared").exists()

    fun hasAllFilesAccess(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun inspectStatus(): StandaloneEnvStatus {
        val boot = isBootstrapped()
        val oc = isOpenCodeInstalled()
        val versionFile = File(rootfsDir, ".opencode_version")
        val ver = if (oc && versionFile.exists()) versionFile.readText().trim() else ""
        val sizeMb = if (rootfsDir.exists()) dirSizeBytes(rootfsDir) / (1024L * 1024L) else 0L
        return StandaloneEnvStatus(
            isBootstrapped = boot,
            isOpenCodeInstalled = oc,
            openCodeVersion = ver,
            isStorageLinked = isStorageLinked(),
            hasAllFilesAccess = hasAllFilesAccess(),
            diskUsageMb = sizeMb,
        )
    }

    fun buildProotProcess(
        command: List<String>,
        extraEnv: Map<String, String> = emptyMap(),
        workDirVirtual: String = "/root",
    ): ProcessBuilder {
        rootfsDir.mkdirs()
        homeDir.mkdirs()
        tmpDir.mkdirs()
        File(rootfsDir, "tmp").mkdirs()

        val args = mutableListOf(
            prootBin.absolutePath,
            "--link2symlink",
            "-0",
            "-r", rootfsDir.absolutePath,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "${tmpDir.absolutePath}:/dev/shm",
        )
        val sdcard = File("/sdcard")
        if (sdcard.exists()) {
            args.addAll(listOf("-b", "/sdcard:/sdcard"))
        }
        val storage = File("/storage")
        if (storage.exists()) {
            args.addAll(listOf("-b", "/storage:/storage"))
        }
        args.addAll(
            listOf(
                "-w", workDirVirtual,
                "/usr/bin/env", "-i",
                "HOME=/root",
                "USER=root",
                "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                "TERM=xterm-256color",
                "LANG=C.UTF-8",
                "LC_ALL=C.UTF-8",
                "TMPDIR=/tmp",
                "SHELL=/bin/bash",
                "DEBIAN_FRONTEND=noninteractive",
            )
        )
        extraEnv.forEach { (k, v) -> args.add("$k=$v") }
        args.addAll(command)

        val pb = ProcessBuilder(args)
        pb.environment().apply {
            put("PROOT_LOADER", prootLoader.absolutePath)
            put("PROOT_TMP_DIR", tmpDir.absolutePath)
            put("LD_LIBRARY_PATH", nativeLibDir.absolutePath)
        }
        pb.redirectErrorStream(true)
        return pb
    }

    suspend fun runInProot(
        shellCmd: String,
        extraEnv: Map<String, String> = emptyMap(),
        onLine: (String) -> Unit = {},
    ): Int = withContext(Dispatchers.IO) {
        checkNotCancelled()
        val pb = buildProotProcess(
            command = listOf("/bin/bash", "-lc", shellCmd),
            extraEnv = extraEnv,
        )
        val proc = pb.start()
        activeProcess = proc
        try {
            BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    if (cancelled) {
                        runCatching { proc.destroyForcibly() }
                        break
                    }
                    line?.let(onLine)
                }
            }
            val code = proc.waitFor()
            checkNotCancelled()
            code
        } finally {
            if (activeProcess === proc) activeProcess = null
        }
    }

    suspend fun bootstrapAndSetup(
        selectedPackages: List<String>,
        onProgress: (step: String, progress: Float, log: String) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        cancelled = false
        runCatching {
            if (!isProotAvailable()) {
                error("Embedded proot runtime is missing from this APK build.")
            }

            // Clean up any legacy Termux rootfs from earlier prototype builds
            val legacyRootfs = File(context.filesDir, "rootfs")
            if (legacyRootfs.exists()) {
                onProgress("Cleaning legacy files...", 0.02f, "$ rm -rf legacy rootfs")
                legacyRootfs.deleteRecursively()
            }

            if (!isBootstrapped()) {
                checkNotCancelled()
                onProgress("Resolving Debian arm64 rootfs...", 0.04f, "$ curl -s termux/proot-distro releases (debian aarch64)")
                val (tag, rootfsUrl) = fetchDebianRootfsUrl()
                    ?: error("Could not find Debian aarch64 rootfs in proot-distro releases")

                val tarXzFile = File(context.cacheDir, "debian-aarch64.tar.xz")
                onProgress("Downloading Debian rootfs ($tag)...", 0.08f, "$ curl -L $rootfsUrl")
                downloadFile(rootfsUrl, tarXzFile) { dlPct ->
                    onProgress("Downloading Debian rootfs...", 0.08f + dlPct * 0.24f, "")
                }

                checkNotCancelled()
                onProgress("Extracting Debian rootfs...", 0.34f, "$ tar -xJf debian-aarch64.tar.xz -C /")
                extractTarXzStrippingRoot(tarXzFile, rootfsDir)
                tarXzFile.delete()
                ensureDebianConfig()
                onProgress("Debian base extracted", 0.44f, "Debian arm64 rootfs ready.")
            } else {
                ensureDebianConfig()
                onProgress("Debian base already installed", 0.42f, "Reusing existing Debian rootfs.")
            }

            setupStorageSymlinks()
            checkNotCancelled()

            // Safe non-interactive Debian apt update & upgrade
            onProgress("Updating & upgrading Debian...", 0.48f, "$ apt-get update && apt-get upgrade -y")
            val upgradeCode = runInProot(
                "apt-get update -y </dev/null && " +
                    "apt-get upgrade -y " +
                    "-o Dpkg::Options::=\"--force-confdef\" " +
                    "-o Dpkg::Options::=\"--force-confold\" </dev/null"
            ) { line ->
                onProgress("Upgrading Debian packages...", 0.58f, line)
            }
            if (upgradeCode != 0) {
                onProgress("Base upgrade finished (code $upgradeCode)", 0.60f, "Continuing setup...")
            }

            checkNotCancelled()
            // Install official upstream OpenCode Linux arm64 binary
            onProgress("Downloading latest OpenCode...", 0.64f, "$ curl -s anomalyco/opencode releases/latest (linux-arm64)")
            installLatestOpenCodeInternal { line ->
                onProgress("Installing OpenCode...", 0.76f, line)
            }

            checkNotCancelled()
            // Install selected Debian dev tool bundles
            val cleanPkgs = selectedPackages.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (cleanPkgs.isNotEmpty()) {
                onProgress("Installing tools (${cleanPkgs.size})...", 0.80f, "$ apt-get install -y ${cleanPkgs.joinToString(" ")}")
                val pkgList = cleanPkgs.joinToString(" ")
                val code = runInProot(
                    "apt-get install -y --no-install-recommends " +
                        "-o Dpkg::Options::=\"--force-confdef\" " +
                        "-o Dpkg::Options::=\"--force-confold\" $pkgList </dev/null && " +
                        "([ -x /usr/bin/batcat ] && ln -sf /usr/bin/batcat /usr/local/bin/bat || true) && " +
                        "([ -x /usr/bin/fdfind ] && ln -sf /usr/bin/fdfind /usr/local/bin/fd || true)"
                ) { line ->
                    onProgress("Installing Debian tools...", 0.90f, line)
                }
                if (code != 0) {
                    onProgress("Packages finished (code $code)", 0.96f, "Some optional packages exited with code $code")
                }
            }

            onProgress("Debian environment ready!", 1.0f, "✓ Debian Linux + OpenCode ready on 127.0.0.1:4097")
        }
    }

    suspend fun installLatestOpenCode(onLog: (String) -> Unit = {}): Result<String> = withContext(Dispatchers.IO) {
        cancelled = false
        runCatching {
            if (!isBootstrapped()) error("Debian environment is not installed yet.")
            installLatestOpenCodeInternal(onLog)
        }
    }

    private suspend fun installLatestOpenCodeInternal(onLog: (String) -> Unit): String {
        val (tag, tarGzUrl) = fetchLatestReleaseAssetWithTag(
            apiUrl = OPENCODE_LINUX_RELEASE_API,
            assetMatcher = { it == "opencode-linux-arm64.tar.gz" },
        ) ?: error("Could not find opencode-linux-arm64.tar.gz in latest anomalyco/opencode release")

        val tarGzFile = File(context.cacheDir, "opencode-linux-arm64.tar.gz")
        onLog("$ curl -L $tarGzUrl")
        downloadFile(tarGzUrl, tarGzFile) {}

        checkNotCancelled()
        onLog("$ tar -xzf opencode-linux-arm64.tar.gz -C /usr/local/bin/")
        val targetBin = File(rootfsDir, "usr/local/bin/opencode")
        targetBin.parentFile?.mkdirs()
        var extracted = false
        TarArchiveInputStream(GzipCompressorInputStream(BufferedInputStream(FileInputStream(tarGzFile)))).use { tis ->
            var entry = tis.nextEntry
            while (entry != null) {
                val baseName = entry.name.substringAfterLast('/')
                if (!entry.isDirectory && baseName == "opencode") {
                    FileOutputStream(targetBin).use { fos ->
                        tis.copyTo(fos, 32 * 1024)
                    }
                    runCatching { Os.chmod(targetBin.absolutePath, 0b111_101_101) } // 0755
                    extracted = true
                    break
                }
                entry = tis.nextEntry
            }
        }
        tarGzFile.delete()
        if (!extracted || !targetBin.exists()) {
            error("Failed to extract opencode binary from $tarGzUrl")
        }

        val cleanVer = tag.removePrefix("opencode-").removePrefix("v")
        File(rootfsDir, ".opencode_version").writeText(cleanVer)
        onLog("✓ Installed OpenCode $cleanVer -> /usr/local/bin/opencode")
        return cleanVer
    }

    suspend fun installPackages(packages: List<String>, onLog: (String) -> Unit = {}): Result<Unit> = withContext(Dispatchers.IO) {
        cancelled = false
        runCatching {
            if (!isBootstrapped()) error("Debian environment is not installed yet.")
            val clean = packages.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (clean.isEmpty()) return@runCatching
            val code = runInProot(
                "apt-get update -y </dev/null && " +
                    "apt-get install -y --no-install-recommends " +
                    "-o Dpkg::Options::=\"--force-confdef\" " +
                    "-o Dpkg::Options::=\"--force-confold\" ${clean.joinToString(" ")} </dev/null"
            ) { onLog(it) }
            if (code != 0) error("Package install exited with code $code")
        }
    }

    fun setupStorageSymlinks() {
        homeDir.mkdirs()
        val storageDir = File(homeDir, "storage")
        storageDir.mkdirs()
        val links = mapOf(
            "shared" to "/sdcard",
            "downloads" to "/sdcard/Download",
            "dcim" to "/sdcard/DCIM",
            "documents" to "/sdcard/Documents",
            "movies" to "/sdcard/Movies",
            "music" to "/sdcard/Music",
            "pictures" to "/sdcard/Pictures",
        )
        links.forEach { (name, target) ->
            val linkFile = File(storageDir, name)
            runCatching {
                if (linkFile.exists()) linkFile.delete()
                Os.symlink(target, linkFile.absolutePath)
            }
        }
    }

    suspend fun removeEnvironment(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (rootfsDir.exists()) rootfsDir.deleteRecursively()
            val legacy = File(context.filesDir, "rootfs")
            if (legacy.exists()) legacy.deleteRecursively()
        }
    }

    private fun ensureDebianConfig() {
        val etcDir = File(rootfsDir, "etc")
        etcDir.mkdirs()
        File(etcDir, "resolv.conf").writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
        File(rootfsDir, "tmp").apply {
            mkdirs()
            runCatching { Os.chmod(absolutePath, 0b111_111_111) }
        }
        // Ensure /usr/local/bin exists
        File(rootfsDir, "usr/local/bin").mkdirs()
        // Prevent apt sandbox user (_apt) permission issues inside proot
        val aptConfD = File(etcDir, "apt/apt.conf.d")
        aptConfD.mkdirs()
        File(aptConfD, "99proot-sandbox").writeText("APT::Sandbox::User \"root\";\n")
        ensureBridgeAndAgentsConfig()
    }

    /**
     * Installs lightweight Android Bridge CLI wrappers (/usr/local/bin/xdg-open, open-edit, android-clip)
     * and writes default OpenCode global AGENTS.md instructions (if not already present) so the AI knows
     * it is running inside Debian arm64 proot on Android.
     */
    fun ensureBridgeAndAgentsConfig() {
        val localBin = File(rootfsDir, "usr/local/bin")
        localBin.mkdirs()

        val xdgOpen = File(localBin, "xdg-open")
        xdgOpen.writeText(
            """#!/bin/sh
if [ -z "${'$'}1" ]; then
  echo "Usage: xdg-open <url-or-file>" >&2
  exit 1
fi
if [ -z "${'$'}OPENCODE_ANDROID_BRIDGE_URL" ]; then
  echo "Android bridge not active." >&2
  exit 1
fi
TARGET="${'$'}1"
case "${'$'}TARGET" in
  http://*|https://*|mailto:*|tel:*|geo:*) ;;
  /*) ;;
  *) TARGET="${'$'}PWD/${'$'}TARGET" ;;
esac
exec curl -fsS -H "X-Bridge-Token: ${'$'}OPENCODE_ANDROID_BRIDGE_TOKEN" \
  -X POST --data-raw "${'$'}TARGET" \
  "${'$'}OPENCODE_ANDROID_BRIDGE_URL/open?mode=view" >/dev/null
"""
        )
        runCatching { Os.chmod(xdgOpen.absolutePath, 0b111_101_101) }

        val openEdit = File(localBin, "open-edit")
        openEdit.writeText(
            """#!/bin/sh
if [ -z "${'$'}1" ]; then
  echo "Usage: open-edit <file>" >&2
  exit 1
fi
if [ -z "${'$'}OPENCODE_ANDROID_BRIDGE_URL" ]; then
  echo "Android bridge not active." >&2
  exit 1
fi
TARGET="${'$'}1"
case "${'$'}TARGET" in
  /*) ;;
  *) TARGET="${'$'}PWD/${'$'}TARGET" ;;
esac
exec curl -fsS -H "X-Bridge-Token: ${'$'}OPENCODE_ANDROID_BRIDGE_TOKEN" \
  -X POST --data-raw "${'$'}TARGET" \
  "${'$'}OPENCODE_ANDROID_BRIDGE_URL/open?mode=edit" >/dev/null
"""
        )
        runCatching { Os.chmod(openEdit.absolutePath, 0b111_101_101) }

        val androidClip = File(localBin, "android-clip")
        androidClip.writeText(
            """#!/bin/sh
if [ -z "${'$'}OPENCODE_ANDROID_BRIDGE_URL" ]; then
  echo "Android bridge not active." >&2
  exit 1
fi
if [ "${'$'}1" = "--set" ] || [ "${'$'}1" = "-i" ]; then
  exec curl -fsS -H "X-Bridge-Token: ${'$'}OPENCODE_ANDROID_BRIDGE_TOKEN" \
    -X POST --data-binary @- \
    "${'$'}OPENCODE_ANDROID_BRIDGE_URL/clipboard" >/dev/null
else
  exec curl -fsS -H "X-Bridge-Token: ${'$'}OPENCODE_ANDROID_BRIDGE_TOKEN" \
    "${'$'}OPENCODE_ANDROID_BRIDGE_URL/clipboard"
fi
"""
        )
        runCatching { Os.chmod(androidClip.absolutePath, 0b111_101_101) }

        listOf("open", "termux-open", "termux-open-url").forEach { alias ->
            val link = File(localBin, alias)
            runCatching {
                if (link.exists()) link.delete()
                Os.symlink("/usr/local/bin/xdg-open", link.absolutePath)
            }
        }

        // Write default global OpenCode AGENTS.md only if user hasn't created one yet
        val agentsDir = File(homeDir, ".config/opencode")
        agentsDir.mkdirs()
        val agentsFile = File(agentsDir, "AGENTS.md")
        if (!agentsFile.exists()) {
            agentsFile.writeText(
                """# Runtime Environment (OpenCode Android Standalone)

- **OS & Architecture**: Debian Linux (`aarch64` / `arm64`) running inside `proot` on an Android device (not bare-metal desktop Linux).
- **Limitations**: No `systemd`/`systemctl`, no Docker daemon, no kernel modules, no X11/Wayland display server. Do not use `sudo` (you already run as `root` inside `proot`).
- **Packages**: Use `apt-get install -y` for Debian `arm64` packages. Always install `arm64`/`aarch64` binaries (never `x86_64`/`amd64`).
- **Android Storage**: The user's Android internal storage is mounted at `/sdcard` (also linked at `/root/storage/shared`, `/root/storage/downloads`, `/root/storage/documents`). Files inside `/root` are also accessible to other Android apps via the Android Files app (`OpenCode`).
- **Android Bridge Commands**:
  - `xdg-open <url-or-file>` (or `open`): Opens URLs (including OAuth login links) in the user's Android browser, or opens files in Android viewer apps.
  - `open-edit <file>`: Opens a file in an Android text editor with read/write permission so edits save back directly.
  - `android-clip` / `android-clip --set`: Reads or writes the Android clipboard.
"""
            )
        }
    }

    private fun extractTarXzStrippingRoot(tarXzFile: File, destRoot: File) {
        destRoot.mkdirs()
        TarArchiveInputStream(XZCompressorInputStream(BufferedInputStream(FileInputStream(tarXzFile)))).use { tis ->
            val buf = ByteArray(32 * 1024)
            var entry = tis.nextEntry
            while (entry != null) {
                checkNotCancelled()
                val rawName = entry.name.trimStart('.', '/')
                val rel = if (rawName.contains('/')) rawName.substringAfter('/') else ""
                if (rel.isNotEmpty() && !rel.startsWith("dev/") && rel != "dev") {
                    val outFile = File(destRoot, rel)
                    when {
                        entry.isDirectory -> {
                            outFile.mkdirs()
                            runCatching { Os.chmod(outFile.absolutePath, entry.mode and 0xFFF) }
                        }
                        entry.isSymbolicLink -> {
                            outFile.parentFile?.mkdirs()
                            if (outFile.exists()) outFile.delete()
                            runCatching { Os.symlink(entry.linkName, outFile.absolutePath) }
                        }
                        entry.isLink -> {
                            val linkTargetRel = entry.linkName.trimStart('.', '/').substringAfter('/', "")
                            val targetFile = File(destRoot, linkTargetRel)
                            outFile.parentFile?.mkdirs()
                            if (outFile.exists()) outFile.delete()
                            runCatching {
                                if (targetFile.exists()) Os.link(targetFile.absolutePath, outFile.absolutePath)
                            }
                        }
                        entry.isFile -> {
                            outFile.parentFile?.mkdirs()
                            if (outFile.exists()) outFile.delete()
                            FileOutputStream(outFile).use { fos ->
                                var n: Int
                                while (tis.read(buf).also { n = it } != -1) {
                                    fos.write(buf, 0, n)
                                }
                            }
                            runCatching { Os.chmod(outFile.absolutePath, entry.mode and 0xFFF) }
                        }
                    }
                }
                entry = tis.nextEntry
            }
        }
    }

    private fun fetchDebianRootfsUrl(): Pair<String, String>? {
        val req = Request.Builder()
            .url(PROOT_DISTRO_RELEASES_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "OpenCode-Android-Standalone")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("GitHub API returned HTTP ${resp.code}")
            val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
            for (rel in arr) {
                val obj = rel.jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.content.orEmpty()
                val assets = obj["assets"]?.jsonArray ?: continue
                for (asset in assets) {
                    val aObj = asset.jsonObject
                    val name = aObj["name"]?.jsonPrimitive?.content.orEmpty()
                    val dl = aObj["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
                    if (name.startsWith("debian-") && name.contains("aarch64") && name.endsWith(".tar.xz") && dl.isNotBlank()) {
                        return tag to dl
                    }
                }
            }
            return null
        }
    }

    private fun fetchLatestReleaseAssetWithTag(
        apiUrl: String,
        assetMatcher: (String) -> Boolean,
    ): Pair<String, String>? {
        val req = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "OpenCode-Android-Standalone")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("GitHub API returned HTTP ${resp.code}")
            val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            val tag = obj["tag_name"]?.jsonPrimitive?.content.orEmpty()
            val assets = obj["assets"]?.jsonArray ?: return null
            for (asset in assets) {
                val aObj = asset.jsonObject
                val name = aObj["name"]?.jsonPrimitive?.content.orEmpty()
                val dl = aObj["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
                if (assetMatcher(name) && dl.isNotBlank()) {
                    return tag to dl
                }
            }
            return null
        }
    }

    private fun downloadFile(url: String, dest: File, onProgress: (Float) -> Unit) {
        checkNotCancelled()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "OpenCode-Android-Standalone")
            .build()
        val call = http.newCall(req)
        activeCall = call
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed: HTTP ${resp.code}")
                val body = resp.body ?: error("Empty download body")
                val total = body.contentLength().coerceAtLeast(1L)
                var downloaded = 0L
                dest.parentFile?.mkdirs()
                body.byteStream().use { input ->
                    FileOutputStream(dest).use { output ->
                        val buf = ByteArray(32 * 1024)
                        var n: Int
                        while (input.read(buf).also { n = it } != -1) {
                            checkNotCancelled()
                            output.write(buf, 0, n)
                            downloaded += n
                            onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } finally {
            if (activeCall === call) activeCall = null
        }
    }

    private fun dirSizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var sum = 0L
        file.listFiles()?.forEach { child ->
            val isSymlink = runCatching {
                child.canonicalPath != child.absolutePath
            }.getOrDefault(false)
            if (!isSymlink) {
                sum += dirSizeBytes(child)
            }
        }
        return sum
    }
}
