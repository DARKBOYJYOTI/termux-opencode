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
                subtitle = "python3, python3-pip, python3-venv, python3-pil",
                packages = listOf("python3", "python3-pip", "python3-venv", "python3-pil"),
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
    val sysdataDir: File get() = File(context.filesDir, "proot-sysdata")
    val l2sDir: File get() = File(rootfsDir, ".l2s")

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

    private fun canReadHostProcFile(path: String): Boolean = runCatching {
        FileInputStream(File(path)).use { it.read() >= 0 }
    }.getOrDefault(false)

    private fun buildFakeProcStat(): String {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val btime = (System.currentTimeMillis() / 1000L - 124L).coerceAtLeast(1700000000L)
        return buildString {
            appendLine("cpu  10500 0 8500 500000 120 0 40 0 0 0")
            for (i in 0 until cores) {
                appendLine("cpu$i 1300 0 1050 62500 15 0 5 0 0 0")
            }
            appendLine("intr 0")
            appendLine("ctxt 120000")
            appendLine("btime $btime")
            appendLine("processes 420")
            appendLine("procs_running 1")
            appendLine("procs_blocked 0")
            appendLine("softirq 0 0 0 0 0 0 0 0 0 0 0")
        }
    }

    private fun buildFakeProcVmstat(): String = buildString {
        appendLine("nr_free_pages 524288")
        appendLine("nr_zone_inactive_anon 65536")
        appendLine("nr_zone_active_anon 131072")
        appendLine("nr_zone_inactive_file 131072")
        appendLine("nr_zone_active_file 65536")
        appendLine("pgpgin 0")
        appendLine("pgpgout 0")
        appendLine("pswpin 0")
        appendLine("pswpout 0")
        appendLine("pgfault 1024")
        appendLine("pgmajfault 0")
    }

    private fun appendFallbackSysdataBinds(args: MutableList<String>) {
        sysdataDir.mkdirs()

        // Mask Android's host /sys/fs/selinux so SELinux-aware Debian tools (ls, cp, dpkg)
        // don't trip on Android SELinux labels inside the container.
        if (File("/sys/fs/selinux").exists()) {
            val sysEmpty = File(sysdataDir, "sys_empty").apply { mkdirs() }
            args.addAll(listOf("-b", "${sysEmpty.absolutePath}:/sys/fs/selinux"))
        }

        // Only bind static fallback /proc stubs when Android SELinux blocks reading the real
        // host /proc entry (Android 11+), matching proot-distro behavior.
        val procStubs: List<Triple<String, String, () -> String>> = listOf(
            Triple("/proc/loadavg", "loadavg") { "0.12 0.07 0.02 2/165 765\n" },
            Triple("/proc/uptime", "uptime") { "124.08 932.80\n" },
            Triple("/proc/stat", "stat") { buildFakeProcStat() },
            Triple("/proc/vmstat", "vmstat") { buildFakeProcVmstat() },
            Triple("/proc/version", "version") {
                "Linux version 6.2.1-PRoot-Distro (proot@termux) (gcc (GCC) 13.3.0, GNU ld (GNU Binutils) 2.42) #1 SMP PREEMPT_DYNAMIC\n"
            },
            Triple("/proc/sys/kernel/cap_last_cap", "sysctl_cap_last_cap") { "40\n" },
            Triple("/proc/sys/fs/inotify/max_user_watches", "sysctl_inotify_max_user_watches") { "4096\n" },
            Triple("/proc/sys/kernel/overflowuid", "sysctl_kernel_overflowuid") { "65534\n" },
            Triple("/proc/sys/kernel/overflowgid", "sysctl_kernel_overflowgid") { "65534\n" },
        )

        for ((targetPath, stubName, contentProvider) in procStubs) {
            if (!canReadHostProcFile(targetPath)) {
                val stubFile = File(sysdataDir, stubName)
                runCatching {
                    if (!stubFile.exists() || stubFile.length() == 0L) {
                        stubFile.writeText(contentProvider())
                    }
                    args.addAll(listOf("-b", "${stubFile.absolutePath}:$targetPath"))
                }
            }
        }
    }

    fun buildProotProcess(
        command: List<String>,
        extraEnv: Map<String, String> = emptyMap(),
        workDirVirtual: String = "/root",
    ): ProcessBuilder {
        rootfsDir.mkdirs()
        homeDir.mkdirs()
        tmpDir.mkdirs()
        l2sDir.mkdirs()
        runCatching { Os.chmod(tmpDir.absolutePath, 0b111_111_111) }
        File(rootfsDir, "tmp").mkdirs()

        val dohActive = StandaloneDohProxy.ensureStarted()
        if (File(rootfsDir, "etc").exists()) {
            ensureResolvConf(dohActive)
        }

        val args = mutableListOf(
            prootBin.absolutePath,
            "--kill-on-exit",
            "--link2symlink",
            "-L",
            "--sysvipc",
            "-0",
        )
        if (dohActive) {
            // port_switch shifts loopback ports < 1024 by +2000 (127.0.0.1:53 -> 127.0.0.1:2053)
            // so Debian DNS queries route transparently through StandaloneDohProxy (Cloudflare DoH).
            args.add("-p")
        }
        args.addAll(
            listOf(
                "-r", rootfsDir.absolutePath,
                "-b", "/dev",
                "-b", "/proc",
                "-b", "/sys",
                "-b", "${tmpDir.absolutePath}:/dev/shm",
            )
        )
        if (File("/dev/urandom").exists()) {
            args.addAll(listOf("-b", "/dev/urandom:/dev/random"))
        }
        if (File("/proc/self/fd").exists()) {
            args.addAll(listOf("-b", "/proc/self/fd:/dev/fd"))
        }
        listOf(0 to "stdin", 1 to "stdout", 2 to "stderr").forEach { (fd, name) ->
            if (File("/proc/self/fd/$fd").exists()) {
                args.addAll(listOf("-b", "/proc/self/fd/$fd:/dev/$name"))
            }
        }
        appendFallbackSysdataBinds(args)
        if (AiPermissionManager.isSdcardEnabled(context)) {
            val sdcard = File("/sdcard")
            if (sdcard.exists()) {
                args.addAll(listOf("-b", "/sdcard:/sdcard"))
            }
            val storage = File("/storage")
            if (storage.exists()) {
                args.addAll(listOf("-b", "/storage:/storage"))
            }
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
                "TZ=${DeviceTimeHelper.prootTzValue(rootfsDir)}",
                "DEBIAN_FRONTEND=noninteractive",
            )
        )
        extraEnv.forEach { (k, v) -> args.add("$k=$v") }
        args.addAll(command)

        val pb = ProcessBuilder(args)
        pb.environment().apply {
            // Never inherit host LD_PRELOAD (crashes glibc binaries) or PROOT_NO_SECCOMP
            // (disables kernel seccomp mode 2 BPF acceleration).
            remove("LD_PRELOAD")
            remove("PROOT_NO_SECCOMP")
            put("PROOT_LOADER", prootLoader.absolutePath)
            put("PROOT_TMP_DIR", tmpDir.absolutePath)
            put("PROOT_L2S_DIR", l2sDir.absolutePath)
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
            if (sysdataDir.exists()) sysdataDir.deleteRecursively()
            val legacy = File(context.filesDir, "rootfs")
            if (legacy.exists()) legacy.deleteRecursively()
        }
    }

    private fun ensureResolvConf(dohActive: Boolean) {
        val etcDir = File(rootfsDir, "etc")
        etcDir.mkdirs()
        val resolv = File(etcDir, "resolv.conf")
        // Replace broken/dangling symlinks shipped in Debian rootfs tarballs
        val isSymlink = runCatching { Os.readlink(resolv.absolutePath) }.isSuccess
        if (isSymlink) {
            runCatching { resolv.delete() }
        }
        // Respect explicit user-managed resolv.conf if marked with '# custom'
        val existing = runCatching { if (resolv.exists()) resolv.readText() else "" }.getOrDefault("")
        if (existing.lineSequence().any { it.trim().equals("# custom", ignoreCase = true) }) {
            return
        }
        // Linux glibc MAXNS = 3: keep exactly 3 nameservers (DoH loopback + Cloudflare IPv4 + IPv6)
        val desired = if (dohActive) {
            "# Managed by OpenCode Standalone (Cloudflare DoH + IPv4/IPv6)\n" +
                "nameserver 127.0.0.1\n" +
                "nameserver 1.1.1.1\n" +
                "nameserver 2606:4700:4700::1111\n"
        } else {
            "# Managed by OpenCode Standalone (Cloudflare IPv4/IPv6)\n" +
                "nameserver 1.1.1.1\n" +
                "nameserver 1.0.0.1\n" +
                "nameserver 2606:4700:4700::1111\n"
        }
        if (existing != desired) {
            runCatching { resolv.writeText(desired) }
        }
    }

    fun ensureDebianConfig() {
        val etcDir = File(rootfsDir, "etc")
        etcDir.mkdirs()
        ensureResolvConf(StandaloneDohProxy.ensureStarted())
        val hosts = File(etcDir, "hosts")
        if (!hosts.exists() || !hosts.readText().contains("127.0.0.1")) {
            hosts.writeText("127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n")
        }
        File(rootfsDir, "tmp").apply {
            mkdirs()
            runCatching { Os.chmod(absolutePath, 0b111_111_111) }
        }
        // Ensure /usr/local/bin exists
        File(rootfsDir, "usr/local/bin").mkdirs()
        // Prevent apt sandbox user (_apt) permission issues inside proot & speed up apt/dpkg
        // without stripping docs/manpages so full Debian CLI remains intact.
        val aptConfD = File(etcDir, "apt/apt.conf.d")
        aptConfD.mkdirs()
        File(aptConfD, "99proot-sandbox").writeText("APT::Sandbox::User \"root\";\n")
        File(aptConfD, "99proot-speed").writeText("Acquire::Languages \"none\";\n")
        val dpkgConfD = File(etcDir, "dpkg/dpkg.cfg.d")
        dpkgConfD.mkdirs()
        File(dpkgConfD, "99proot-speed").writeText("force-unsafe-io\n")
        ensureBridgeAndAgentsConfig()
    }

    private val agentsFile: File
        get() = File(File(homeDir, ".config/opencode"), "AGENTS.md")

    /**
     * Installs lightweight Android Bridge CLI wrappers in /usr/local/bin/ and keeps
     * the auto-managed environment + live permissions block in /root/.config/opencode/AGENTS.md
     * synced without ever erasing the user's custom instructions.
     */
    fun ensureBridgeAndAgentsConfig() {
        val localBin = File(rootfsDir, "usr/local/bin")
        localBin.mkdirs()

        fun writeBin(name: String, script: String) {
            val f = File(localBin, name)
            f.writeText(script)
            runCatching { Os.chmod(f.absolutePath, 0b111_101_101) }
        }

        val guard = """if [ -z "${'$'}OPENCODE_ANDROID_BRIDGE_URL" ]; then
  echo "Android bridge not active." >&2
  exit 1
fi"""
        val curlBase = """curl -sS --max-time 65 -w "\n%{http_code}" -H "X-Bridge-Token: ${'$'}OPENCODE_ANDROID_BRIDGE_TOKEN""""
        val curlHelper = """_bridge_req() {
  RESP=${'$'}($curlBase "${'$'}@")
  CODE=${'$'}(printf '%s' "${'$'}RESP" | tail -n 1)
  BODY=${'$'}(printf '%s' "${'$'}RESP" | sed '${'$'}d')
  if [ "${'$'}CODE" -ge 200 ] && [ "${'$'}CODE" -lt 300 ]; then
    [ -n "${'$'}BODY" ] && printf '%s\n' "${'$'}BODY"
    exit 0
  else
    [ -n "${'$'}BODY" ] && printf '%s\n' "${'$'}BODY" >&2 || echo "Bridge error HTTP ${'$'}CODE" >&2
    exit 1
  fi
}"""

        writeBin(
            "xdg-open",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: xdg-open <url-or-file>" >&2; exit 1; }
$guard
$curlHelper
TARGET="${'$'}1"
case "${'$'}TARGET" in
  [a-zA-Z]*:*) ;;
  /*) ;;
  *) TARGET="${'$'}PWD/${'$'}TARGET" ;;
esac
_bridge_req -X POST --data-raw "${'$'}TARGET" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/open?mode=view"
"""
        )

        writeBin(
            "open-edit",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: open-edit <file>" >&2; exit 1; }
$guard
$curlHelper
TARGET="${'$'}1"
case "${'$'}TARGET" in
  /*) ;;
  *) TARGET="${'$'}PWD/${'$'}TARGET" ;;
esac
_bridge_req -X POST --data-raw "${'$'}TARGET" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/open?mode=edit"
"""
        )

        writeBin(
            "android-apps",
            """#!/bin/sh
$guard
$curlHelper
_bridge_req "${'$'}OPENCODE_ANDROID_BRIDGE_URL/apps"
"""
        )

        writeBin(
            "android-launch",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-launch <app-name-or-package>" >&2; exit 1; }
$guard
$curlHelper
_bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/launch"
"""
        )

        writeBin(
            "android-clip",
            """#!/bin/sh
$guard
$curlHelper
if [ "${'$'}1" = "--set" ] || [ "${'$'}1" = "-i" ]; then
  shift
  if [ "${'$'}#" -gt 0 ]; then
    _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/clipboard"
  else
    _bridge_req -X POST --data-binary @- "${'$'}OPENCODE_ANDROID_BRIDGE_URL/clipboard"
  fi
else
  _bridge_req "${'$'}OPENCODE_ANDROID_BRIDGE_URL/clipboard"
fi
"""
        )

        writeBin(
            "android-notify",
            """#!/bin/sh
TITLE="${'$'}{1:-OpenCode}"
BODY="${'$'}{2:-Task update}"
$guard
$curlHelper
_bridge_req -G --data-urlencode "title=${'$'}TITLE" --data-urlencode "body=${'$'}BODY" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/notify"
"""
        )

        writeBin(
            "android-toast",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-toast <message>" >&2; exit 1; }
$guard
$curlHelper
_bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/toast"
"""
        )

        writeBin(
            "android-vibrate",
            """#!/bin/sh
MS="${'$'}{1:-200}"
$guard
$curlHelper
_bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/vibrate?ms=${'$'}MS"
"""
        )

        writeBin(
            "android-tts",
            """#!/bin/sh
$guard
$curlHelper
if [ "${'$'}1" = "--langs" ] || [ "${'$'}1" = "--voices" ] || [ "${'$'}1" = "-l" ]; then
  shift 1
  _bridge_req -G --data-urlencode "list=1" --data-urlencode "q=${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/tts"
fi
VOICE_TAG=""
LANG_TAG=""
RATE=""
PITCH=""
EMOTION=""
INTENSITY=""
JSON_MODE=""
while [ "${'$'}#" -gt 0 ]; do
  case "${'$'}1" in
    --voice|-v) VOICE_TAG="${'$'}2"; shift 2 ;;
    --lang) LANG_TAG="${'$'}2"; shift 2 ;;
    --rate) RATE="${'$'}2"; shift 2 ;;
    --pitch) PITCH="${'$'}2"; shift 2 ;;
    --emotion|-e) EMOTION="${'$'}2"; shift 2 ;;
    --intensity|-i) INTENSITY="${'$'}2"; shift 2 ;;
    --json|-j) JSON_MODE="1"; shift 1 ;;
    *) break ;;
  esac
done
[ -z "${'$'}1" ] && { echo "Usage: android-tts [--voices [filter]] | [--voice bn-IN-TanishaaNeural] [--emotion sweet] [--intensity 0.8] [--json] <text|json>" >&2; exit 1; }
_bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/tts?voice=${'$'}VOICE_TAG&lang=${'$'}LANG_TAG&rate=${'$'}RATE&pitch=${'$'}PITCH&emotion=${'$'}EMOTION&intensity=${'$'}INTENSITY&json=${'$'}JSON_MODE"
"""
        )

        writeBin(
            "android-torch",
            """#!/bin/sh
STATE="${'$'}{1:-on}"
$guard
$curlHelper
_bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/torch?state=${'$'}STATE"
"""
        )

        writeBin(
            "android-share",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-share [--file <path>] <text>" >&2; exit 1; }
$guard
$curlHelper
if [ "${'$'}1" = "--file" ] && [ -n "${'$'}2" ]; then
  F="${'$'}2"
  case "${'$'}F" in /*) ;; *) F="${'$'}PWD/${'$'}F" ;; esac
  shift 2
  _bridge_req -G --data-urlencode "file=${'$'}F" --data-urlencode "text=${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/share"
else
  _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/share"
fi
"""
        )

        writeBin(
            "android-info",
            """#!/bin/sh
$guard
$curlHelper
_bridge_req "${'$'}OPENCODE_ANDROID_BRIDGE_URL/info"
"""
        )

        writeBin(
            "android-alarm",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-alarm <hour 0-23> [minute 0-59] [message]" >&2; exit 1; }
H="${'$'}1"; M="${'$'}{2:-0}"; shift 2 2>/dev/null || true
$guard
$curlHelper
_bridge_req -G --data-urlencode "hour=${'$'}H" --data-urlencode "minute=${'$'}M" --data-urlencode "message=${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/alarm"
"""
        )

        writeBin(
            "android-timer",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-timer <seconds> [message]" >&2; exit 1; }
SEC="${'$'}1"; shift 1
$guard
$curlHelper
_bridge_req -G --data-urlencode "seconds=${'$'}SEC" --data-urlencode "message=${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/timer"
"""
        )

        writeBin(
            "android-settings",
            """#!/bin/sh
PAGE="${'$'}{1:-main}"
$guard
$curlHelper
_bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/settings?page=${'$'}PAGE"
"""
        )

        writeBin(
            "android-wifi",
            """#!/bin/sh
STATE="${'$'}{1:-panel}"
$guard
$curlHelper
_bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/wifi?state=${'$'}STATE"
"""
        )

        writeBin(
            "android-bluetooth",
            """#!/bin/sh
STATE="${'$'}{1:-on}"
$guard
$curlHelper
_bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/bluetooth?state=${'$'}STATE"
"""
        )

        writeBin(
            "android-sys-settings",
            """#!/bin/sh
[ -z "${'$'}2" ] && { echo "Usage: android-sys-settings <volume_media|volume_ring|volume_alarm|ringer|brightness|auto_brightness|timeout|auto_rotate> <value>" >&2; exit 1; }
$guard
$curlHelper
_bridge_req -G --data-urlencode "action=${'$'}1" --data-urlencode "value=${'$'}2" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/sys-settings"
"""
        )

        writeBin(
            "android-contacts",
            """#!/bin/sh
$guard
$curlHelper
_bridge_req -G --data-urlencode "q=${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/contacts"
"""
        )

        writeBin(
            "android-location",
            """#!/bin/sh
$guard
$curlHelper
_bridge_req "${'$'}OPENCODE_ANDROID_BRIDGE_URL/location"
"""
        )

        writeBin(
            "android-sms-read",
            """#!/bin/sh
LIMIT="${'$'}{1:-15}"; shift 1 2>/dev/null || true
$guard
$curlHelper
_bridge_req -G --data-urlencode "limit=${'$'}LIMIT" --data-urlencode "q=${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/sms"
"""
        )

        writeBin(
            "android-sms-send",
            """#!/bin/sh
[ -z "${'$'}2" ] && { echo "Usage: android-sms-send <phone-number> <message>" >&2; exit 1; }
TO="${'$'}1"; shift 1
$guard
$curlHelper
_bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/sms?to=${'$'}TO"
"""
        )

        writeBin(
            "android-call",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-call <phone-number>" >&2; exit 1; }
$guard
$curlHelper
_bridge_req -X POST --data-raw "${'$'}1" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/call"
"""
        )

        writeBin(
            "android-media",
            """#!/bin/sh
ACT="${'$'}{1:-toggle}"
$guard
$curlHelper
_bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/media?action=${'$'}ACT"
"""
        )

        writeBin(
            "android-calendar-read",
            """#!/bin/sh
DAYS="${'$'}{1:-7}"
$guard
$curlHelper
_bridge_req "${'$'}OPENCODE_ANDROID_BRIDGE_URL/calendar?days=${'$'}DAYS"
"""
        )

        writeBin(
            "android-calendar-add",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-calendar-add <title> [start_ms] [end_ms] [desc]" >&2; exit 1; }
TITLE="${'$'}1"; START="${'$'}{2:-}"; END="${'$'}{3:-}"; DESC="${'$'}{4:-}"
$guard
$curlHelper
_bridge_req -X POST -G --data-urlencode "title=${'$'}TITLE" --data-urlencode "start_ms=${'$'}START" --data-urlencode "end_ms=${'$'}END" --data-urlencode "desc=${'$'}DESC" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/calendar"
"""
        )

        writeBin(
            "android-dnd",
            """#!/bin/sh
STATE="${'$'}{1:-on}"
$guard
$curlHelper
_bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/dnd?state=${'$'}STATE"
"""
        )

        writeBin(
            "android-termux",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-termux <shell-command>" >&2; exit 1; }
$guard
$curlHelper
_bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/termux"
"""
        )

        writeBin(
            "android-shizuku",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-shizuku <privileged-shell-command>" >&2; exit 1; }
$guard
$curlHelper
_bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/shizuku"
"""
        )

        writeBin(
            "android-notifs",
            """#!/bin/sh
$guard
$curlHelper
_bridge_req -G --data-urlencode "q=${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/notifs"
"""
        )

        writeBin(
            "android-notif-reply",
            """#!/bin/sh
[ -z "${'$'}2" ] && { echo "Usage: android-notif-reply <id> <message>" >&2; exit 1; }
ID="${'$'}1"; shift 1
$guard
$curlHelper
_bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/notif-reply?id=${'$'}ID"
"""
        )

        writeBin(
            "android-notif-action",
            """#!/bin/sh
[ -z "${'$'}2" ] && { echo "Usage: android-notif-action <id> <action-index-or-label>" >&2; exit 1; }
ID="${'$'}1"; shift 1
$guard
$curlHelper
_bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/notif-action?id=${'$'}ID"
"""
        )

        writeBin(
            "android-notif-dismiss",
            """#!/bin/sh
[ -z "${'$'}1" ] && { echo "Usage: android-notif-dismiss <id>" >&2; exit 1; }
$guard
$curlHelper
_bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/notif-dismiss?id=${'$'}1"
"""
        )

        writeBin(
            "opencode-memory",
            """#!/bin/sh
CMD="${'$'}1"
[ -z "${'$'}CMD" ] && {
  echo "Usage: opencode-memory <view|save|append|patch|remove|search|delete> [target] [args...]" >&2
  echo "  Targets: user | memory | topic:<name>" >&2
  exit 1
}
shift 1
$guard
$curlHelper
case "${'$'}CMD" in
  view|list)
    _bridge_req -G --data-urlencode "target=${'$'}1" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/memory/view"
    ;;
  search)
    [ -z "${'$'}1" ] && { echo "Usage: opencode-memory search <query>" >&2; exit 1; }
    _bridge_req -G --data-urlencode "q=${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/memory/search"
    ;;
  save|append)
    TARGET="${'$'}1"; [ -z "${'$'}TARGET" ] && { echo "Usage: opencode-memory ${'$'}CMD <user|memory|topic:name> <text>" >&2; exit 1; }
    shift 1
    APPEND_FLAG="false"; [ "${'$'}CMD" = "append" ] && APPEND_FLAG="true"
    if [ -n "${'$'}*" ]; then
      _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/memory/save?target=${'$'}TARGET&append=${'$'}APPEND_FLAG"
    else
      _bridge_req -X POST --data-binary @- "${'$'}OPENCODE_ANDROID_BRIDGE_URL/memory/save?target=${'$'}TARGET&append=${'$'}APPEND_FLAG"
    fi
    ;;
  patch|replace)
    TARGET="${'$'}1"; OLD="${'$'}2"; NEW="${'$'}3"
    [ -z "${'$'}TARGET" ] || [ -z "${'$'}OLD" ] && { echo "Usage: opencode-memory patch <user|memory|topic:name> <old_text> <new_text>" >&2; exit 1; }
    _bridge_req -G --data-urlencode "target=${'$'}TARGET" --data-urlencode "old=${'$'}OLD" --data-urlencode "new=${'$'}NEW" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/memory/patch"
    ;;
  remove|rm)
    TARGET="${'$'}1"; [ -z "${'$'}TARGET" ] && { echo "Usage: opencode-memory remove <user|memory|topic:name> <match_text>" >&2; exit 1; }
    shift 1
    [ -z "${'$'}*" ] && { echo "Usage: opencode-memory remove <user|memory|topic:name> <match_text>" >&2; exit 1; }
    _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/memory/remove?target=${'$'}TARGET"
    ;;
  delete|clear)
    [ -z "${'$'}1" ] && { echo "Usage: opencode-memory delete <user|memory|topic:name>" >&2; exit 1; }
    _bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/memory/delete?target=${'$'}1"
    ;;
  *)
    echo "Unknown subcommand: ${'$'}CMD (use view|save|append|patch|remove|search|delete)" >&2
    exit 1
    ;;
esac
"""
        )

        writeBin(
            "opencode-cron",
            """#!/bin/sh
CMD="${'$'}1"
[ -z "${'$'}CMD" ] && {
  echo "Usage: opencode-cron <list|in|at|daily|agent-daily|every|delete> ..." >&2
  echo "  opencode-cron in <minutes> <message>" >&2
  echo "  opencode-cron at <01:00PM|13:00> <message>" >&2
  echo "  opencode-cron daily <09:00AM|09:00> <message>" >&2
  echo "  opencode-cron agent-daily <09:00AM|09:00> <prompt>" >&2
  echo "  opencode-cron every <minutes> <message>" >&2
  echo "  opencode-cron delete <id>" >&2
  exit 1
}
shift 1
$guard
$curlHelper
case "${'$'}CMD" in
  list)
    _bridge_req "${'$'}OPENCODE_ANDROID_BRIDGE_URL/cron/list"
    ;;
  in)
    MINS="${'$'}1"; shift 1
    [ -z "${'$'}MINS" ] || [ -z "${'$'}*" ] && { echo "Usage: opencode-cron in <minutes> <message>" >&2; exit 1; }
    _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/cron/add?kind=in&val=${'$'}MINS&mode=reminder"
    ;;
  at)
    TM="${'$'}1"; shift 1
    [ -z "${'$'}TM" ] || [ -z "${'$'}*" ] && { echo "Usage: opencode-cron at <time> <message>" >&2; exit 1; }
    _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/cron/add?kind=at&val=${'$'}TM&mode=reminder"
    ;;
  daily)
    TM="${'$'}1"; shift 1
    [ -z "${'$'}TM" ] || [ -z "${'$'}*" ] && { echo "Usage: opencode-cron daily <time> <message>" >&2; exit 1; }
    _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/cron/add?kind=daily&val=${'$'}TM&mode=reminder"
    ;;
  agent-daily)
    TM="${'$'}1"; shift 1
    [ -z "${'$'}TM" ] || [ -z "${'$'}*" ] && { echo "Usage: opencode-cron agent-daily <time> <prompt>" >&2; exit 1; }
    _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/cron/add?kind=daily&val=${'$'}TM&mode=agent"
    ;;
  every)
    MINS="${'$'}1"; shift 1
    [ -z "${'$'}MINS" ] || [ -z "${'$'}*" ] && { echo "Usage: opencode-cron every <minutes> <message>" >&2; exit 1; }
    _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/cron/add?kind=interval&val=${'$'}MINS&mode=reminder"
    ;;
  delete|rm)
    [ -z "${'$'}1" ] && { echo "Usage: opencode-cron delete <id>" >&2; exit 1; }
    _bridge_req -X POST "${'$'}OPENCODE_ANDROID_BRIDGE_URL/cron/delete?id=${'$'}1"
    ;;
  *)
    echo "Unknown subcommand: ${'$'}CMD" >&2
    exit 1
    ;;
esac
"""
        )

        writeBin(
            "opencode-heartbeat",
            """#!/bin/sh
CMD="${'$'}1"
shift 1 2>/dev/null || true
$guard
$curlHelper
case "${'$'}CMD" in
  view|"")
    _bridge_req "${'$'}OPENCODE_ANDROID_BRIDGE_URL/heartbeat/view"
    ;;
  save)
    if [ -n "${'$'}*" ]; then
      _bridge_req -X POST --data-raw "${'$'}*" "${'$'}OPENCODE_ANDROID_BRIDGE_URL/heartbeat/save"
    else
      _bridge_req -X POST --data-binary @- "${'$'}OPENCODE_ANDROID_BRIDGE_URL/heartbeat/save"
    fi
    ;;
  *)
    echo "Usage: opencode-heartbeat <view|save> [checklist]" >&2
    exit 1
    ;;
esac
"""
        )

        listOf("open", "termux-open", "termux-open-url").forEach { alias ->
            val link = File(localBin, alias)
            runCatching {
                if (link.exists()) link.delete()
                Os.symlink("/usr/local/bin/xdg-open", link.absolutePath)
            }
        }

        ensureVirtualDisplaySkillAndMcp()
        syncManagedAgentsSection()
    }

    private fun copyAssetTree(assetPath: String, dest: File) {
        val children = runCatching { context.assets.list(assetPath) }.getOrNull()
        if (children.isNullOrEmpty()) {
            dest.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            if (assetPath.endsWith(".sh") || assetPath.endsWith(".py")) {
                runCatching { Os.chmod(dest.absolutePath, 0b111_101_101) }
            }
        } else {
            dest.mkdirs()
            children.forEach { child ->
                copyAssetTree("$assetPath/$child", File(dest, child))
            }
        }
    }

    private fun ensureVirtualDisplaySkillAndMcp() {
        runCatching {
            val skillDir = File(rootfsDir, "root/.config/opencode/skills/virtual-display-control")
            copyAssetTree("virtual-display-control", skillDir)

            val sdcardDex = File(Environment.getExternalStorageDirectory(), "OpenCode/vd.dex")
            val localDex = File(skillDir, "vd.dex")
            if (localDex.exists() && (!sdcardDex.exists() || sdcardDex.length() != localDex.length())) {
                sdcardDex.parentFile?.mkdirs()
                localDex.copyTo(sdcardDex, overwrite = true)
            }

            val configFile = File(rootfsDir, "root/.config/opencode/opencode.json")
            configFile.parentFile?.mkdirs()
            val rootObj = runCatching {
                if (configFile.exists()) org.json.JSONObject(configFile.readText()) else org.json.JSONObject()
            }.getOrElse { org.json.JSONObject() }
            val mcpObj = rootObj.optJSONObject("mcp") ?: org.json.JSONObject().also { rootObj.put("mcp", it) }
            if (!mcpObj.has("virtual-display")) {
                val vdObj = org.json.JSONObject().apply {
                    put("type", "local")
                    put("command", org.json.JSONArray(listOf(
                        "python3",
                        "/root/.config/opencode/skills/virtual-display-control/mcp/virtual_display_mcp.py",
                    )))
                    put("enabled", false)
                }
                mcpObj.put("virtual-display", vdObj)
                if (!rootObj.has("\$schema")) {
                    rootObj.put("\$schema", "https://opencode.ai/config.json")
                }
                configFile.writeText(rootObj.toString(2) + "\n")
            }
        }
    }

    fun getManagedAgentsBlock(): String {
        AiPermissionManager.init(context)
        AiPermissionManager.syncWithSystemPermissions(context, syncAgents = false)
        val sdcardOn = AiPermissionManager.isSdcardEnabled(context)
        val shizukuEnabled = AiPermissionManager.isCapabilityAvailable(context, AiCapability.SHIZUKU_SHELL) &&
            AiPermissionManager.getPolicy(context, AiCapability.SHIZUKU_SHELL) != PermissionPolicy.DENY
        val enabledLines = AiCapability.entries
            .filter { !it.isToggleOnly && AiPermissionManager.isCapabilityAvailable(context, it) }
            .mapNotNull { cap ->
                when (AiPermissionManager.getPolicy(context, cap)) {
                    PermissionPolicy.ALLOW_ALWAYS -> "  - `${cap.cliHint}` — ${cap.title} (Allowed)"
                    PermissionPolicy.ASK -> "  - `${cap.cliHint}` — ${cap.title} (Will prompt user for approval)"
                    PermissionPolicy.DENY -> null
                }
            }
        return buildString {
            appendLine("<!-- OPENCODE-ANDROID-MANAGED-START -->")
            appendLine("# Runtime Environment (OpenCode Android Standalone)")
            appendLine()
            appendLine("- **OS & Architecture**: Debian Linux (`aarch64` / `arm64`) running inside `proot` on an Android device (not bare-metal desktop Linux).")
            appendLine("- **Limitations**: No `systemd`/`systemctl`, no Docker daemon, no kernel modules, no X11/Wayland display server. Do not use `sudo` (you already run as `root` inside `proot`).")
            appendLine("- **Packages**: Use `apt-get install -y` for Debian `arm64` packages. Always install `arm64`/`aarch64` binaries (never `x86_64`/`amd64`).")
            if (sdcardOn) {
                appendLine("- **Android Storage**: Enabled — `/sdcard` is mounted (and `/root` is also visible in the Android Files app under `OpenCode`).")
            } else {
                appendLine("- **Android Storage**: Sandboxed — `/sdcard` is currently DISABLED in OpenCode Settings > AI Permissions. Work inside `/root` only.")
            }
            if (enabledLines.isNotEmpty()) {
                appendLine("- **Android Bridge CLI Commands** (user-controlled permissions):")
                enabledLines.forEach { appendLine(it) }
            } else {
                appendLine("- **Android Bridge CLI Commands**: All Android bridge permissions are currently denied in Settings > AI Permissions.")
            }
            if (shizukuEnabled) {
                appendLine("- **Shizuku Privileged Shell Rules (`android-shizuku`)**:")
                appendLine("  - **NEVER use `monkey`** to launch apps (unreliable and noisy). Always use `am start` / `cmd package resolve-activity` (or `android-launch`).")
                appendLine("  - **Screenshots & Screen Recordings**: ALWAYS save under `/sdcard/Pictures/OpenCode/` (run `mkdir -p /sdcard/Pictures/OpenCode` first, e.g. `screencap -p /sdcard/Pictures/OpenCode/screen_\$(date +%Y%m%d_%H%M%S).png` or `screenrecord /sdcard/Pictures/OpenCode/rec_\$(date +%Y%m%d_%H%M%S).mp4`). NEVER save screenshots or videos directly to `/sdcard/` root.")
                appendLine("  - **Screen Control / UI Automation**: Store temporary `uiautomator dump` XML files in `/data/local/tmp/ui.xml` (not `/sdcard/`).")
            }
            appendLine("- **Persistent Memory (`opencode-memory`)**: Proactively save durable user context — the user's name, preferred language/tone, device/environment details, recurring project facts/repos, or anything the user asks you to remember — using `opencode-memory append <user|memory|topic:name> <fact>`. Commands: `view [user|memory|topic:<name>]`, `search <query>`, `append <target> <fact>`, `patch <target> <old> <new>`, `remove <target> <match>`, `save <target> <text>`. Keep `user` (<=800 chars) and `memory` (<=1200 chars) concise (compact with `patch`/`remove` when near capacity); store deep notes in `topic:<name>`. Never store passwords/secrets.")
            appendLine("- **Scheduled Tasks & Heartbeat (`opencode-cron`, `opencode-heartbeat`)**: For ANY reminder, timer, or scheduled task (e.g. 'remind me in 1 minute', 'at 01:00 PM', 'daily 09:00 AM'), ALWAYS use `opencode-cron` (`in <min> <msg>`, `at <time> <msg>`, `daily <time> <msg>`, `agent-daily <time> <prompt>`, `list`, `delete <id>`) — NEVER use `sleep` hacks. Always report times in the user's local timezone and 12-hr/24-hr clock format from `<device_clock>`.")
            append("<!-- OPENCODE-ANDROID-MANAGED-END -->")
        }
    }

    fun readUserCustomInstructions(): String {
        val file = agentsFile
        if (!file.exists()) return ""
        val raw = runCatching { file.readText() }.getOrDefault("")
        val startIdx = raw.indexOf("<!-- OPENCODE-ANDROID-MANAGED-START -->")
        val endMarker = "<!-- OPENCODE-ANDROID-MANAGED-END -->"
        val endIdx = raw.indexOf(endMarker)
        if (startIdx >= 0 && endIdx > startIdx) {
            val before = raw.substring(0, startIdx)
            val after = raw.substring(endIdx + endMarker.length)
            return (before + after).trim()
        }
        // Migrate legacy auto-generated AGENTS.md cleanly
        if (raw.trimStart().startsWith("# Runtime Environment (OpenCode Android Standalone)")) {
            return ""
        }
        return raw.trim()
    }

    fun writeUserCustomInstructions(customText: String) {
        val file = agentsFile
        file.parentFile?.mkdirs()
        val managed = getManagedAgentsBlock()
        val cleanCustom = customText.trim()
        val combined = if (cleanCustom.isNotBlank()) {
            "$cleanCustom\n\n$managed\n"
        } else {
            "$managed\n"
        }
        file.writeText(combined)
    }

    fun syncManagedAgentsSection() {
        val custom = readUserCustomInstructions()
        writeUserCustomInstructions(custom)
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
