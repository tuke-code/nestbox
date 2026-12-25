package org.nestbox.app

/**
 * Card K6: what the phone must offer for a guest to run, and how to fix
 * what it lacks. Pure logic, unit-tested on the build machine; the facts
 * come from [DeviceProbe]. Spec: docs/specs/onboarding.md.
 */
object DeviceChecks {
    enum class Id { ABI, PAGE_SIZE, FREE_SPACE, PHANTOM, BATTERY }

    /** UNKNOWN: it could not be read without more rights (root, Shizuku). */
    enum class State { PASS, WARN, FAIL, UNKNOWN }

    /** How a check can be fixed from the app. */
    enum class Fix {
        /** Shell commands as root or through Shizuku; [Check.commands]. */
        SHELL,
        /** The system's dialog for the battery-optimisation exemption. */
        BATTERY_DIALOG,
    }

    data class Check(
        val id: Id,
        val state: State,
        val title: String,
        val detail: String,
        val fix: Fix? = null,
        /** For [Fix.SHELL]: what to run, also shown for `adb shell`. */
        val commands: List<String> = emptyList(),
    )

    /**
     * The phantom-process killer's settings. [read] is false when they could
     * not be read; [limit] is null when the setting is unset (Android then
     * uses [PHANTOM_DEFAULT]).
     */
    data class Phantom(
        val read: Boolean,
        val limit: Int? = null,
        /** Android 14+: "Disable child process restrictions" is on. */
        val monitorDisabled: Boolean? = null,
    )

    data class Facts(
        val abis: List<String>,
        val pageSize: Long,
        val freeBytes: Long,
        val sdk: Int,
        val phantom: Phantom,
        val batteryExempt: Boolean,
    )

    const val HOST_ABI = "arm64-v8a"
    const val PAGE_SIZE = 4096L

    /** Below this, a ROM import and one virtual phone may not fit. */
    const val FREE_FAIL = 1L shl 30
    /** Below this, a second virtual phone may not fit. */
    const val FREE_WARN = 4L shl 30

    /** Android's default when `max_phantom_processes` is unset. */
    const val PHANTOM_DEFAULT = 32
    /** A guest has 40 to 80 processes; other apps (Termux) count too. */
    const val PHANTOM_OK = 256
    /** What the fix sets: no limit. */
    const val PHANTOM_MAX = Int.MAX_VALUE

    /** The commands that lift the phantom-process limit on [sdk]. */
    fun phantomCommands(sdk: Int): List<String> = buildList {
        // Without this, the next config sync from the server can undo it.
        add("device_config set_sync_disabled_for_tests persistent")
        add("device_config put activity_manager max_phantom_processes $PHANTOM_MAX")
        if (sdk >= 34) add("settings put global settings_enable_monitor_phantom_procs false")
    }

    /** The commands that read what [phantomCommands] set. */
    const val PHANTOM_READ =
        "device_config get activity_manager max_phantom_processes; " +
            "settings get global settings_enable_monitor_phantom_procs"

    /** Parses the two lines [PHANTOM_READ] prints. */
    fun parsePhantom(output: String): Phantom {
        val lines = output.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 2) return Phantom(read = false)
        return Phantom(
            read = true,
            limit = lines[0].toIntOrNull(),
            monitorDisabled = lines[1] == "false",
        )
    }

    /** English only: the pure-logic tests call this. The UI passes its language. */
    fun evaluate(f: Facts): List<Check> = evaluate(f, AppLanguage.English)

    fun evaluate(f: Facts, language: AppLanguage): List<Check> =
        listOf(abi(f, language), pageSize(f, language), freeSpace(f, language), phantom(f, language), battery(f, language))

    /** True when nothing stops a guest from running. */
    fun canRun(checks: List<Check>) = checks.none { it.state == State.FAIL }

    private fun text(language: AppLanguage, en: String, zh: String) = if (language == AppLanguage.Chinese) zh else en

    private fun abi(f: Facts, language: AppLanguage): Check {
        val ok = HOST_ABI in f.abis
        return Check(
            Id.ABI,
            if (ok) State.PASS else State.FAIL,
            text(language, "64-bit ARM processor", "64 位 ARM 处理器"),
            if (ok && f.abis.any { it != HOST_ABI }) {
                text(language, "Supported: ${f.abis.joinToString(", ")}.", "支持：${f.abis.joinToString(", ")}。")
            } else if (ok) {
                // 64-bit only (POCO F6, Pixels from the 7): nb-a32 runs the
                // 32-bit code of older systems (arm32-translation.md).
                text(
                    language,
                    "Supported: $HOST_ABI. This phone has no 32-bit support: Nestbox translates the 32-bit code of " +
                        "older systems and apps, which makes them slower.",
                    "支持：$HOST_ABI。这台手机不支持 32 位：Nestbox 会翻译旧系统和应用的 32 位代码，因此会更慢。",
                )
            } else {
                text(
                    language,
                    "This phone offers ${f.abis.joinToString(", ").ifEmpty { "no ABI" }}. " +
                        "Nestbox needs $HOST_ABI.",
                    "这台手机提供 ${f.abis.joinToString(", ").ifEmpty { "无 ABI" }}。Nestbox 需要 $HOST_ABI。",
                )
            },
        )
    }

    private fun pageSize(f: Facts, language: AppLanguage): Check {
        val ok = f.pageSize == PAGE_SIZE
        return Check(
            Id.PAGE_SIZE,
            if (ok) State.PASS else State.FAIL,
            text(language, "Memory page size", "内存页大小"),
            if (ok) {
                text(language, "4 KB, as the guest system expects.", "4 KB，虚拟机系统要求的大小。")
            } else {
                text(
                    language,
                    "${f.pageSize / 1024} KB. The guest system is built for 4 KB pages; " +
                        "phones with larger pages are not supported yet.",
                    "${f.pageSize / 1024} KB。虚拟机系统按 4 KB 页构建；暂不支持更大的内存页。",
                )
            },
        )
    }

    private fun freeSpace(f: Facts, language: AppLanguage): Check {
        val free = formatBytes(f.freeBytes)
        return when {
            f.freeBytes < FREE_FAIL -> Check(
                Id.FREE_SPACE, State.FAIL, text(language, "Free storage", "可用存储空间"),
                text(
                    language,
                    "$free free. A ROM and one virtual phone need about 1 GB.",
                    "可用 $free。一个 ROM 和一台虚拟机大约需要 1 GB。",
                ),
            )
            f.freeBytes < FREE_WARN -> Check(
                Id.FREE_SPACE, State.WARN, text(language, "Free storage", "可用存储空间"),
                text(
                    language,
                    "$free free. Enough for one virtual phone; each one grows with the apps in it.",
                    "可用 $free。足够一台虚拟机；每台虚拟机会随应用增多而变大。",
                ),
            )
            else -> Check(
                Id.FREE_SPACE, State.PASS, text(language, "Free storage", "可用存储空间"),
                text(language, "$free free.", "可用 $free。"),
            )
        }
    }

    private fun phantom(f: Facts, language: AppLanguage): Check {
        val title = text(language, "Background process limit", "后台进程限制")
        if (f.sdk < 31) {
            return Check(Id.PHANTOM, State.PASS, title,
                text(language, "Android ${androidName(f.sdk)} has no such limit.", "Android ${androidName(f.sdk)} 没有此限制。"))
        }
        val p = f.phantom
        val commands = phantomCommands(f.sdk)
        if (!p.read) {
            return Check(
                Id.PHANTOM, State.UNKNOWN, title,
                text(
                    language,
                    "Android stops an app's background processes beyond a limit (32 by default), " +
                        "and a guest needs about 80. Reading the setting needs root, Shizuku or Wireless debugging.",
                    "Android 会在超过限制后停止应用的后台进程（默认 32 个），而一台虚拟机需要约 80 个。读取该设置需要 root、Shizuku 或用无线调试配对。",
                ),
                Fix.SHELL, commands,
            )
        }
        if (p.monitorDisabled == true) {
            return Check(Id.PHANTOM, State.PASS, title,
                text(language, "Child process restrictions are turned off.", "子进程限制已关闭。"))
        }
        val limit = p.limit ?: PHANTOM_DEFAULT
        return if (limit >= PHANTOM_OK) {
            Check(Id.PHANTOM, State.PASS, title,
                text(language, "Limit: ${describeLimit(limit, language)}.", "限制：${describeLimit(limit, language)}。"))
        } else {
            Check(
                Id.PHANTOM, State.FAIL, title,
                text(
                    language,
                    "Limit: $limit${if (p.limit == null) " (Android's default)" else ""}. " +
                        "A guest needs about 80 processes, so Android would stop it. Use Wireless debugging below to turn it off with no computer.",
                    "限制：$limit${if (p.limit == null) "（Android 默认）" else ""}。一台虚拟机需要约 80 个进程，Android 会停止它。可用下方无线调试在手机上关闭。",
                ),
                Fix.SHELL, commands,
            )
        }
    }

    private fun battery(f: Facts, language: AppLanguage): Check = if (f.batteryExempt) {
        Check(
            Id.BATTERY, State.PASS, text(language, "Battery optimisation", "电池优化"),
            text(language, "Nestbox is exempt, so a running guest keeps its network.", "Nestbox 已获豁免，运行中的虚拟机可以保持网络连接。"),
        )
    } else {
        Check(
            Id.BATTERY, State.WARN, text(language, "Battery optimisation", "电池优化"),
            text(
                language,
                "When the screen is off, Android may cut a running guest's network or stop it. " +
                    "An exemption prevents that.",
                "屏幕关闭时，Android 可能切断运行中虚拟机的网络或停止它。申请豁免可以避免这种情况。",
            ),
            Fix.BATTERY_DIALOG,
        )
    }

    private fun describeLimit(limit: Int, language: AppLanguage) =
        if (limit == Int.MAX_VALUE) text(language, "none", "无") else limit.toString()

    private fun androidName(sdk: Int) = when (sdk) {
        29 -> "10"
        30 -> "11"
        else -> "API $sdk"
    }
}
