package cn.qinzhikeji.fireflyfrp.frpc

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

data class FrpcExitInfo(val tunnelId: String, val exitCode: Int, val logTail: String)

/** 每个隧道对应一个 frpc 子进程（nativeLibraryDir/libfrpc.so）。 */
class FrpcManager(private val context: Context) {
    private val processes = ConcurrentHashMap<String, Holder>()
    private val runDir = File(context.filesDir, "run").apply { mkdirs() }
    private val logDir = File(context.filesDir, "logs").apply { mkdirs() }

    private class Holder(val tunnelId: String, val configPath: File, val process: Process) {
        val lines = ArrayDeque<String>()
        val lock = Any()
        @Volatile var suppressExit = false
        @Volatile var logTail: String = ""

        fun append(raw: String?) {
            if (raw == null) return
            val line = ANSI.replace(raw, "").trimEnd()
            if (line.isEmpty()) return
            synchronized(lock) {
                lines.addLast(line)
                while (lines.size > 300) lines.removeFirst()
            }
        }

        fun tail(count: Int = 20): String = synchronized(lock) {
            lines.toList().takeLast(count).joinToString("\n")
        }
    }

    fun frpcBinary(): File = File(context.applicationInfo.nativeLibraryDir, "libfrpc.so")

    fun isRunning(tunnelId: String): Boolean {
        val holder = processes[tunnelId] ?: return false
        return holder.process.isAlive
    }

    fun anyRunning(): Boolean = processes.values.any { it.process.isAlive }

    fun logTail(tunnelId: String): String = processes[tunnelId]?.tail() ?: ""

    fun start(tunnelId: String, config: String, onExit: (FrpcExitInfo) -> Unit) {
        if (isRunning(tunnelId)) throw IllegalStateException("该隧道已经在本机运行")
        val binary = frpcBinary()
        if (!binary.isFile) throw IllegalStateException("找不到 frpc 可执行文件：${binary.absolutePath}")
        val configFile = File(runDir, "$tunnelId.toml")
        configFile.writeText(FrpcConfig.ensureLoginFailExit(config), Charsets.UTF_8)
        val process = try {
            ProcessBuilder(binary.absolutePath, "-c", configFile.absolutePath)
                .redirectErrorStream(true)
                .start()
        } catch (e: Exception) {
            configFile.delete()
            throw IllegalStateException("无法启动 frpc：${e.message}")
        }
        val holder = Holder(tunnelId, configFile, process)
        processes[tunnelId] = holder
        thread(name = "frpc-log-${tunnelId.take(8)}") {
            try {
                process.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { line -> holder.append(line) }
            } catch (_: Exception) {
                // 进程结束时流关闭
            }
        }
        thread(name = "frpc-wait-${tunnelId.take(8)}") {
            val exitCode = try {
                process.waitFor()
            } catch (_: Exception) {
                -1
            }
            Thread.sleep(150)
            // 只有当前仍是该进程的记录时才清理并回调，避免旧进程退出影响紧接着启动的新进程
            val wasCurrent = processes.remove(tunnelId, holder)
            if (!wasCurrent) return@thread
            configFile.delete()
            val tail = holder.tail()
            holder.logTail = tail
            if (!holder.suppressExit) {
                runCatching { onExit(FrpcExitInfo(tunnelId, exitCode, tail)) }
            }
        }
    }

    fun stop(tunnelId: String) {
        val holder = processes.remove(tunnelId) ?: return
        holder.suppressExit = true
        killTree(holder.process)
        holder.configPath.delete()
    }

    fun stopAll() {
        for (id in processes.keys.toList()) stop(id)
    }

    private fun killTree(process: Process) {
        try {
            // Go 静态二进制不会派生子进程，直接强制结束并等待回收
            process.destroyForcibly()
            process.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Exception) {
            runCatching { process.destroyForcibly() }
        }
    }

    fun logDir(): File = logDir

    companion object {
        private val ANSI = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")
    }
}
