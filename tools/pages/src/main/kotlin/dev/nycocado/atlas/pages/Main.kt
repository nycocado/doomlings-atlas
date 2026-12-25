package dev.nycocado.atlas.pages

import java.io.File

fun main(arguments: Array<String>) {
    val repo = Repo(File(System.getenv("PAGES_REPO") ?: "."))
    val (base, head) = if (".." in arguments[1]) arguments[1].split("..").map(repo::commit) else repo.commitsOf(arguments[1].toInt()).toList()
    val (v, u) = repo.savedImages(base, head)
    val t = System.currentTimeMillis()
    val c = compare(v, u)
    println("${System.currentTimeMillis() - t} ms; ${v.size} images; ${c.shots.groupingBy { it.status }.eachCount()}")
    for (s in c.screens.filter { it.changes.isNotEmpty() }) {
        println("${s.name} [${s.shots.joinToString { c.shots[it].variant + ":" + c.shots[it].status }}] unchanged ${s.unchanged} ${c.shots[s.shots[0]].renamedFrom ?: ""}")
        for (id in s.changes) {
            val ch = c.change(id)
            println("  $id")
            ch.places.filter { c.shots[it.shot].screen == s.name }.forEach { println("      ${c.shots[it.shot].variant}: ${it.difference}") }
            val also = ch.places.filter { c.shots[it.shot].screen != s.name }.groupBy { c.shots[it.shot].screen }
            if (also.isNotEmpty()) println("      also " + also.map { (k, x) -> "$k(${x.joinToString("+") { c.shots[it.shot].variant }})" })
        }
    }
    println("NEW/GONE " + c.screens.filter { it.changes.isEmpty() }.map { s -> "${s.name}(${s.shots.joinToString("+") { c.shots[it].variant + ":" + c.shots[it].status }})" })
}
