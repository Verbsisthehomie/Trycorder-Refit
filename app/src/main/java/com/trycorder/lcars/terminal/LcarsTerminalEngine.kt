package com.trycorder.lcars.terminal

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class ShellOutput(
    val lines: List<String>,
    val isError: Boolean = false,
    val newWorkingDir: String? = null
)

/**
 * Interactive Android POSIX Shell Terminal Engine (/system/bin/sh) with persistent
 * working directory, real command execution, process cancellation, and built-in
 * LCARS network/system diagnostic commands.
 *
 * Note: Does not download or execute external Termux binaries (compliant with Android W^X
 * and Google Play Dynamic Code Loading policies).
 */
class LcarsTerminalEngine(context: Context) {

    val defaultDir: String = context.filesDir.absolutePath

    @Volatile
    private var activeProcess: Process? = null

    fun cancelRunningProcess() {
        try {
            activeProcess?.destroyForcibly()
        } catch (_: Throwable) {
        }
        activeProcess = null
    }

    suspend fun execute(
        rawCommand: String,
        currentDir: String,
        stardate: String
    ): ShellOutput = withContext(Dispatchers.IO) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return@withContext ShellOutput(emptyList())

        val parts = cmd.split(Regex("\\s+"))
        val head = parts.first().lowercase()

        when (head) {
            "help" -> return@withContext ShellOutput(
                listOf(
                    "BUILT-IN LCARS COMMANDS:",
                    "  help              Show this reference",
                    "  clear             Clear terminal buffer",
                    "  cd <dir>          Change working directory",
                    "  dns <host>        Resolve A/AAAA DNS records",
                    "  portscan <host>   Scan common TCP ports (21,22,53,80,443,8080,8443)",
                    "  stardate          Print current LCARS stardate",
                    "ANDROID POSIX SHELL (/system/bin/sh):",
                    "  ls, pwd, uname -a, id, ip addr, ip route, ping -c 3 8.8.8.8,",
                    "  getprop, df -h, free -m, ps, netstat, uptime, date, cat"
                )
            )
            "stardate" -> return@withContext ShellOutput(
                listOf("STARDATE $stardate // SECTOR 001G // ANDROID SHELL READY")
            )
            "cd" -> {
                val target = parts.getOrNull(1) ?: defaultDir
                val resolved = when {
                    target == "~" -> File(defaultDir)
                    target.startsWith("/") -> File(target)
                    else -> File(currentDir, target)
                }.canonicalFile
                return@withContext if (resolved.exists() && resolved.isDirectory) {
                    ShellOutput(
                        lines = listOf(resolved.absolutePath),
                        newWorkingDir = resolved.absolutePath
                    )
                } else {
                    ShellOutput(
                        lines = listOf("cd: no such directory: $target"),
                        isError = true
                    )
                }
            }
            "dns" -> {
                val host = parts.getOrNull(1)
                    ?: return@withContext ShellOutput(listOf("Usage: dns <hostname>"), isError = true)
                return@withContext try {
                    val addrs = InetAddress.getAllByName(host)
                    ShellOutput(addrs.map { "${it.hostName} -> ${it.hostAddress}" })
                } catch (e: Throwable) {
                    ShellOutput(listOf("dns error: ${e.message}"), isError = true)
                }
            }
            "portscan" -> {
                val host = parts.getOrNull(1)
                    ?: return@withContext ShellOutput(listOf("Usage: portscan <host_or_ip>"), isError = true)
                val ports = listOf(21, 22, 23, 53, 80, 110, 143, 443, 445, 3306, 5432, 8080, 8443)
                val out = mutableListOf("SCANNING $host (${ports.size} common TCP ports)...")
                var openCount = 0
                for (p in ports) {
                    try {
                        Socket().use { s ->
                            s.connect(InetSocketAddress(host, p), 350)
                            out.add("  [OPEN] TCP/$p")
                            openCount++
                        }
                    } catch (_: Throwable) {
                    }
                }
                if (openCount == 0) out.add("  No common ports responded within timeout.")
                return@withContext ShellOutput(out)
            }
        }

        // Execute via on-device Android POSIX /system/bin/sh
        try {
            val workDir = File(currentDir).takeIf { it.exists() && it.isDirectory } ?: File(defaultDir)
            val pb = ProcessBuilder("/system/bin/sh", "-c", cmd)
                .directory(workDir)
                .redirectErrorStream(true)
            val proc = pb.start()
            activeProcess = proc

            val outputLines = mutableListOf<String>()
            val reader = BufferedReader(InputStreamReader(proc.inputStream))
            var line: String?
            val ansiRegex = Regex("\u001B\\[[;\\d]*m")
            while (reader.readLine().also { line = it } != null && outputLines.size < 160) {
                outputLines.add(line!!.replace(ansiRegex, ""))
            }
            val exitCode = proc.waitFor()
            activeProcess = null

            if (outputLines.isEmpty()) {
                outputLines.add(if (exitCode == 0) "[OK]" else "[EXIT CODE $exitCode]")
            }
            ShellOutput(lines = outputLines, isError = exitCode != 0)
        } catch (e: Throwable) {
            activeProcess = null
            ShellOutput(
                lines = listOf("sh error: ${e.message ?: "Command terminated"}"),
                isError = true
            )
        }
    }
}
