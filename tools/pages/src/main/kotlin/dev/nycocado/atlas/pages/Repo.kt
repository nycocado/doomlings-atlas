package dev.nycocado.atlas.pages

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

private const val REFERENCE = "app/src/screenshotTestDebug/reference"

/** A problem to tell whoever ran the command, who can do something about it. */
class Problem(
    message: String,
) : Exception(message)

/** The git repository, read at any commit without touching the files checked out. */
class Repo(
    val dir: File,
) {
    /** The address of the repository on GitHub, for the links of a page. */
    val url: String by lazy {
        val remote = git("remote", "get-url", "origin").trim()
        "https://github.com/" + remote.removeSuffix(".git").substringAfter("github.com").trimStart(':', '/')
    }

    fun commit(revision: String) = git("rev-parse", "--verify", "$revision^{commit}").trim()

    fun file(
        commit: String,
        path: String,
    ): ByteArray = run("git", "show", "$commit:$path")

    /** The base and the last commit of a PR, open or merged, fetched if they aren't here. */
    fun commitsOf(pr: Int): Pair<String, String> {
        val answer = String(run("gh", "pr", "view", "$pr", "--json", "baseRefOid,headRefOid"))
        val (base, head) =
            Json.parseToJsonElement(answer).jsonObject.let { json ->
                listOf("baseRefOid", "headRefOid").map { json.getValue(it).jsonPrimitive.content }
            }
        val missing =
            listOf(base, head).filter {
                runCatching { git("rev-parse", "--verify", "--quiet", "$it^{commit}") }.isFailure
            }
        if (missing.isNotEmpty()) git("fetch", "--quiet", "origin", *missing.toTypedArray())
        return git("merge-base", base, head).trim() to head
    }

    /** The saved images of the screenshot tests that differ between two commits, and the paths of the others. */
    fun savedImages(
        base: String,
        head: String,
    ): Pair<List<Version>, List<String>> {
        val lines =
            git("-c", "diff.renameLimit=0", "diff", "--name-status", "-M", "-z", base, head, "--", REFERENCE)
                .split('\u0000')
                .filter(String::isNotEmpty)
                .iterator()
        val before = mutableListOf<String>()
        val after = mutableListOf<String>()
        val renames = mutableMapOf<String, String>()
        while (lines.hasNext()) {
            val status = lines.next()
            val path = lines.next()
            if (status != "A") before += path
            if (status.startsWith("R")) after += lines.next().also { renames[path] = it }
            if (status == "A" || status == "M") after += path
        }
        val versions =
            pairs(before, after, renames).map { (old, new) ->
                Version(old, new, { file(base, old!!) }, { file(head, new!!) })
            }
        val all =
            git(
                "ls-tree",
                "-r",
                "-z",
                "--name-only",
                head,
                "--",
                REFERENCE,
            ).split('\u0000').filter(String::isNotEmpty)
        return versions to all - after.toSet()
    }

    private fun git(vararg arguments: String) = String(run("git", *arguments))

    private fun run(vararg command: String): ByteArray {
        val process = ProcessBuilder(*command).directory(dir).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val output = process.inputStream.readAllBytes()
        if (process.waitFor() != 0) throw Problem("failed: ${command.joinToString(" ")}")
        return output
    }
}
