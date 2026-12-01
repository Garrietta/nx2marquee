package com.nx.android.data

import com.nx.android.domain.PortablePack
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * 构建配置（configs/ 下的一个文件夹）在 App 侧的读法：列出、读包记录、漂移检查、删除。
 * 全是纯文件读取（清单是 JSON，摘要就是 sha256），不起 guest 进程——构建页与重建弹窗都要随点随开。
 *
 * 文件夹形态（见 device-build-configs）：configs/<title ID>--<标签>/，里面 manifest.json
 * （标题、描述、逐文件 sha256、overlay 路径的基线摘要）、profile/、overlay/。
 */
object Configs {

    /** 一个构建配置：文件夹名是身份，标题与描述是给人看的 */
    data class Entry(
        val name: String,        // 文件夹名（<tid>--<标签>）
        val title: String,       // 清单的标题（导入的默认是导入时间）
        val description: String, // 清单的描述（可为空）
        val digest: String,      // 内容指纹（逐文件摘要算出）
        val porter: Boolean,     // 改了移植器本身（overlay 里有 porter/ 文件）：构建会跑配置里的 porter
    )

    /** 数据包的 built_from：这包是从哪份配置（或 main）构建的 */
    data class BuiltFrom(val kind: String, val folder: String, val title: String)

    private const val MANIFEST = "manifest.json"
    private const val SCHEMA = "nx2a.config.v1"

    /** 某个游戏的全部配置，新的在前（文件夹名以时间戳结尾，倒序即最新） */
    fun list(configsDir: File, titleId: String): List<Entry> {
        val prefix = "$titleId--"
        return (configsDir.listFiles() ?: emptyArray())
            .filter { it.isDirectory && it.name.startsWith(prefix) }
            .sortedByDescending { it.name }
            .mapNotNull { folder ->
                val man = readManifest(folder) ?: return@mapNotNull null
                val files = man.optJSONObject("files")
                Entry(
                    name = folder.name,
                    title = man.optString("title", folder.name),
                    description = man.optString("description", ""),
                    digest = digestOf(man),
                    porter = files?.keys()?.asSequence()?.any { it.startsWith("overlay/porter/") } == true,
                )
            }
    }

    /** 数据包记录的那一份：没有记录（旧包）或记的是 main，都返回 kind = 对应值 */
    fun builtFrom(pack: File): BuiltFrom = runCatching {
        val man = JSONObject(File(pack, PortablePack.MANIFEST).readText())
        val built = man.optJSONObject("built_from") ?: return@runCatching BuiltFrom("", "", "")
        BuiltFrom(
            kind = built.optString("kind", ""),
            folder = built.optString("folder", ""),
            title = built.optString("title", ""),
        )
    }.getOrDefault(BuiltFrom("", "", ""))

    /**
     * 漂移：配置 overlay 覆盖的共享文件，自它记录基线摘以来被 APK 更新动过——这份配置可能不再适合新代码。
     * 纯档案表（没有 overlay）的配置永远不会漂移。
     */
    fun drift(configFolder: File, toolDir: File): List<String> {
        val man = readManifest(configFolder) ?: return emptyList()
        val refs = man.optJSONObject("base_refs") ?: return emptyList()
        return refs.keys().asSequence().filter { path ->
            val base = refs.optString(path, "")
            val target = File(toolDir, path)
            base.isEmpty() || !target.isFile || sha256(target) != base
        }.toList()
    }

    /** 删除一个配置文件夹（只动它自己，别的游戏、别的配置与主代码树都不受影响） */
    fun delete(configFolder: File): Boolean = configFolder.deleteRecursively()

    private fun readManifest(folder: File): JSONObject? = runCatching {
        val man = JSONObject(File(folder, MANIFEST).readText())
        if (man.optString("schema") == SCHEMA) man else null
    }.getOrNull()

    /** 清单的逐文件摘要算出配置指纹（与 porter 的 config_store.digest_of 同一算法） */
    private fun digestOf(man: JSONObject): String {
        val files = man.optJSONObject("files") ?: return ""
        val h = MessageDigest.getInstance("SHA-256")
        for (path in files.keys().asSequence().sorted()) {
            h.update(path.toByteArray(Charsets.UTF_8)); h.update(0.toByte())
            h.update(files.optString(path).toByteArray(Charsets.UTF_8)); h.update(0.toByte())
        }
        return h.digest().hex()
    }

    private fun sha256(file: File): String {
        val h = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                h.update(buf, 0, n)
            }
        }
        return h.digest().hex()
    }

    private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
