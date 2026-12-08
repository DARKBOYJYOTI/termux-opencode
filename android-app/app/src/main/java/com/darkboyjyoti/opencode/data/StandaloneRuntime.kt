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
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

enum class RuntimeBackend(val displayName: String, val available: Boolean) {
    TERMUX("Termux (Native Android)", true),
    DEBIAN("Debian Linux (proot)", false),
}

data class PackageBundle(
    val id: String,
    val title: String,
    val subtitle: String,
    val packages: List<String>,
    val defaultSelected: Boolean,
)

data class StandaloneEnvStatus(
    val backend: RuntimeBackend = RuntimeBackend.TERMUX,
    val isBootstrapped: Boolean = false,
    val isOpenCodeInstalled: Boolean = false,
    val openCodeVersion: String = "",
    val isStorageLinked: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val diskUsageMb: Long = 0L,
)

class StandaloneRuntime(private val context: Context) {

    companion object {
        const val TERMUX_PREFIX_VIRTUAL = "/data/data/com.termux/files/usr"
        const val TERMUX_HOME_VIRTUAL = "/data/data/com.termux/files/home"
        private const val TERMUX_BOOTSTRAP_RELEASE_API =
            "https://api.github.com/repos/termux/termux-packages/releases/latest"
        private const val OPENCODE_RELEASE_API =
            "https://api.github.com/repos/DARKBOYJYOTI/termux-opencode/releases/latest"

        val DEFAULT_PACKAGE_BUNDLES = listOf(
            PackageBundle(
                id = "core_cli",
                title = "Core Dev & Search Tools",
                subtitle = "git, curl, ripgrep, bat, fd, jq, grep, tree, unzip, openssh",
                packages = listOf("git", "curl", "ripgrep", "bat", "fd", "jq", "grep", "tree", "unzip", "openssh"),
                defaultSelected = true,
            ),
            PackageBundle(
                id = "python",
                title = "Python 3 Runtime",
                subtitle = "python (for scripts, MCP servers & automation)",
                packages = listOf("python"),
                defaultSelected = false,
            ),
            PackageBundle(
                id = "nodejs",
                title = "Node.js LTS",
                subtitle = "nodejs-lts (npm, npx, TypeScript & JS tooling)",
                packages = listOf("nodejs-lts"),
                defaultSelected = false,
            ),
        )
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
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

    val rootfsDir: File get() = File(context.filesDir, "rootfs")
    val usrDir: File get() = File(rootfsDir, "usr")
    val homeDir: File get() = File(rootfsDir, "home")
    val tmpDir: File get() = File(rootfsDir, "tmp")

    private val nativeLibDir: File get() = File(context.applicationInfo.nativeLibraryDir)
    val prootBin: File get() = File(nativeLibDir, "libproot.so")
    val prootLoader: File get() = File(nativeLibDir, "libproot_loader.so")

    fun isProotAvailable(): Boolean = prootBin.exists() && prootLoader.exists()

    fun isBootstrapped(): Boolean =
        File(usrDir, "bin/bash").exists() && File(usrDir, "bin/dpkg").exists()

    fun isOpenCodeInstalled(): Boolean =
        File(usrDir, "bin/opencode").exists() || File(usrDir, "lib/opencode/opencode").exists()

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
            backend = RuntimeBackend.TERMUX,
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
        workDirVirtual: String = TERMUX_HOME_VIRTUAL,
    ): ProcessBuilder {
        usrDir.mkdirs()
        homeDir.mkdirs()
        tmpDir.mkdirs()

        val args = mutableListOf(
            prootBin.absolutePath,
            "-0",
            "--link2symlink",
            "-b", "${usrDir.absolutePath}:$TERMUX_PREFIX_VIRTUAL",
            "-b", "${homeDir.absolutePath}:$TERMUX_HOME_VIRTUAL",
            "-b", "${tmpDir.absolutePath}:$TERMUX_PREFIX_VIRTUAL/tmp",
            "-b", "/dev:/dev",
            "-b", "/proc:/proc",
            "-b", "/sys:/sys",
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
                "$TERMUX_PREFIX_VIRTUAL/bin/env", "-i",
                "HOME=$TERMUX_HOME_VIRTUAL",
                "PREFIX=$TERMUX_PREFIX_VIRTUAL",
                "PATH=$TERMUX_PREFIX_VIRTUAL/bin:/system/bin:/system/xbin",
                "LD_LIBRARY_PATH=$TERMUX_PREFIX_VIRTUAL/lib",
                "TMPDIR=$TERMUX_PREFIX_VIRTUAL/tmp",
                "TERM=xterm-256color",
                "LANG=en_US.UTF-8",
                "SSL_CERT_FILE=$TERMUX_PREFIX_VIRTUAL/etc/tls/cert.pem",
                "CURL_CA_BUNDLE=$TERMUX_PREFIX_VIRTUAL/etc/tls/cert.pem",
                "BUN_PTY_LIB=$TERMUX_PREFIX_VIRTUAL/lib/librust_pty.so",
                "SHELL=$TERMUX_PREFIX_VIRTUAL/bin/bash",
            )
        )
        extraEnv.forEach { (k, v) -> args.add("$k=$v") }
        args.addAll(command)

        val pb = ProcessBuilder(args)
        pb.environment().apply {
            put("PROOT_LOADER", prootLoader.absolutePath)
            put("PROOT_TMP_DIR", tmpDir.absolutePath)
            put("PROOT_NO_SECCOMP", "1")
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
            command = listOf("$TERMUX_PREFIX_VIRTUAL/bin/bash", "-lc", shellCmd),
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

            if (!isBootstrapped()) {
                checkNotCancelled()
                onProgress("Resolving latest Termux bootstrap...", 0.04f, "Fetching termux-packages latest release...")
                val bootstrapUrl = fetchLatestReleaseAssetUrl(
                    apiUrl = TERMUX_BOOTSTRAP_RELEASE_API,
                    assetMatcher = { it == "bootstrap-aarch64.zip" },
                ) ?: error("Could not find bootstrap-aarch64.zip in Termux releases")

                val zipFile = File(context.cacheDir, "bootstrap-aarch64.zip")
                onProgress("Downloading Termux bootstrap...", 0.08f, "Downloading $bootstrapUrl")
                downloadFile(bootstrapUrl, zipFile) { dlPct ->
                    onProgress("Downloading Termux bootstrap...", 0.08f + dlPct * 0.24f, "")
                }

                checkNotCancelled()
                onProgress("Extracting Termux environment...", 0.34f, "Extracting bootstrap archive...")
                extractTermuxBootstrap(zipFile)
                zipFile.delete()
                ensureDnsConfig()
                configureCloudflareMirror()
                onProgress("Configured Cloudflare mirror", 0.42f, "Set apt repo -> packages-cf.termux.dev")
            } else {
                configureCloudflareMirror()
                onProgress("Termux base already installed", 0.40f, "Using Cloudflare Termux mirror (packages-cf.termux.dev).")
            }

            setupStorageSymlinks()
            checkNotCancelled()

            // Safe non-interactive apt-get update & upgrade using Cloudflare mirror (zero prompts, keeps conffiles)
            onProgress("Updating & upgrading Termux packages...", 0.46f, "apt-get update && apt-get upgrade -y (Cloudflare CDN)...")
            val upgradeCode = runInProot(
                "DEBIAN_FRONTEND=noninteractive apt-get update -y </dev/null && " +
                    "DEBIAN_FRONTEND=noninteractive apt-get upgrade -y " +
                    "-o Dpkg::Options::=\"--force-confdef\" " +
                    "-o Dpkg::Options::=\"--force-confold\" </dev/null"
            ) { line ->
                onProgress("Upgrading base packages...", 0.56f, line)
            }
            if (upgradeCode != 0) {
                onProgress("Base upgrade finished (code $upgradeCode)", 0.58f, "Continuing setup...")
            }

            checkNotCancelled()
            // Install latest OpenCode release from GitHub
            onProgress("Downloading latest OpenCode...", 0.62f, "Checking DARKBOYJYOTI/termux-opencode latest release...")
            installLatestOpenCodeInternal { line ->
                onProgress("Installing OpenCode...", 0.74f, line)
            }

            checkNotCancelled()
            // Install selected Termux packages
            val cleanPkgs = selectedPackages.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (cleanPkgs.isNotEmpty()) {
                onProgress("Installing dev tools (${cleanPkgs.size})...", 0.80f, "apt-get install -y ${cleanPkgs.joinToString(" ")}")
                val pkgList = cleanPkgs.joinToString(" ")
                val code = runInProot(
                    "DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends " +
                        "-o Dpkg::Options::=\"--force-confdef\" " +
                        "-o Dpkg::Options::=\"--force-confold\" $pkgList </dev/null"
                ) { line ->
                    onProgress("Installing dev tools...", 0.90f, line)
                }
                if (code != 0) {
                    onProgress("Packages finished with warnings (exit $code)", 0.96f, "Some optional packages exited with code $code")
                }
            }

            onProgress("Environment ready!", 1.0f, "Standalone OpenCode environment is ready.")
        }
    }

    suspend fun installLatestOpenCode(onLog: (String) -> Unit = {}): Result<String> = withContext(Dispatchers.IO) {
        cancelled = false
        runCatching {
            if (!isBootstrapped()) error("Termux environment is not installed yet.")
            configureCloudflareMirror()
            installLatestOpenCodeInternal(onLog)
        }
    }

    private suspend fun installLatestOpenCodeInternal(onLog: (String) -> Unit): String {
        val (tag, debUrl) = fetchLatestReleaseAssetWithTag(
            apiUrl = OPENCODE_RELEASE_API,
            assetMatcher = { it.endsWith("_aarch64.deb") && it.startsWith("opencode") },
        ) ?: error("Could not find opencode_*_aarch64.deb in latest GitHub release")

        val debName = debUrl.substringAfterLast('/')
        tmpDir.mkdirs()
        val debFile = File(tmpDir, debName)
        onLog("Downloading $debName ($tag)...")
        downloadFile(debUrl, debFile) {}

        onLog("Installing $debName via dpkg...")
        val exitCode = runInProot(
            "DEBIAN_FRONTEND=noninteractive dpkg -i $TERMUX_PREFIX_VIRTUAL/tmp/$debName || " +
                "DEBIAN_FRONTEND=noninteractive apt-get install -f -y"
        ) { line -> onLog(line) }
        debFile.delete()
        if (exitCode != 0 && !isOpenCodeInstalled()) {
            error("OpenCode installation failed (exit $exitCode)")
        }
        val cleanVer = tag.removePrefix("opencode-").removePrefix("v")
        File(rootfsDir, ".opencode_version").writeText(cleanVer)
        onLog("OpenCode $cleanVer installed.")
        return cleanVer
    }

    suspend fun installPackages(packages: List<String>, onLog: (String) -> Unit = {}): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isBootstrapped()) error("Termux environment is not installed yet.")
            val clean = packages.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (clean.isEmpty()) return@runCatching
            val code = runInProot(
                "DEBIAN_FRONTEND=noninteractive apt-get update -y && " +
                    "DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends ${clean.joinToString(" ")}"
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
            if (rootfsDir.exists()) {
                rootfsDir.deleteRecursively()
            }
        }
    }

    private fun extractTermuxBootstrap(zipFile: File) {
        usrDir.mkdirs()
        homeDir.mkdirs()
        tmpDir.mkdirs()

        val symlinks = mutableListOf<Pair<String, String>>()
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            val buffer = ByteArray(32 * 1024)
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (name == "SYMLINKS.txt") {
                    val text = zis.readBytes().toString(Charsets.UTF_8)
                    text.lineSequence().forEach { line ->
                        val parts = line.split("←")
                        if (parts.size == 2) {
                            symlinks.add(parts[0] to parts[1])
                        }
                    }
                } else {
                    val outFile = File(usrDir, name)
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            var read: Int
                            while (zis.read(buffer).also { read = it } != -1) {
                                fos.write(buffer, 0, read)
                            }
                        }
                        if (name.startsWith("bin/") ||
                            name.startsWith("libexec/") ||
                            name.startsWith("lib/apt/methods/") ||
                            name.endsWith(".sh")
                        ) {
                            runCatching { Os.chmod(outFile.absolutePath, 0b111_101_101) } // 0755
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        symlinks.forEach { (target, linkRel) ->
            val linkFile = File(usrDir, linkRel)
            runCatching {
                linkFile.parentFile?.mkdirs()
                if (linkFile.exists()) linkFile.delete()
                Os.symlink(target, linkFile.absolutePath)
            }
        }
    }

    private fun ensureDnsConfig() {
        val etcDir = File(usrDir, "etc")
        etcDir.mkdirs()
        val resolv = File(etcDir, "resolv.conf")
        if (!resolv.exists()) {
            resolv.writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
        }
    }

    /** Configure Termux APT to use the fast Cloudflare-cached mirror. */
    private fun configureCloudflareMirror() {
        val aptDir = File(usrDir, "etc/apt")
        aptDir.mkdirs()
        val sources = File(aptDir, "sources.list")
        sources.writeText(
            "# Official Termux Cloudflare-cached repository\n" +
                "deb https://packages-cf.termux.dev/apt/termux-main stable main\n"
        )
    }

    private fun fetchLatestReleaseAssetUrl(
        apiUrl: String,
        assetMatcher: (String) -> Boolean,
    ): String? = fetchLatestReleaseAssetWithTag(apiUrl, assetMatcher)?.second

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
            val body = resp.body?.string().orEmpty()
            val obj = json.parseToJsonElement(body).jsonObject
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
            // Do not follow symlinks (especially ~/storage -> /sdcard)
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
