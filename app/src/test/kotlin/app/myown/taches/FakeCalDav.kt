package app.myown.taches

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest

/** Faux serveur CalDAV en mémoire : objets, versions (ETag) et refus 412 quand la version a changé. */
class FakeCalDav : Dispatcher() {
    val server = MockWebServer().also { it.dispatcher = this }
    /** Chemin de l'objet : version et contenu. */
    val objects = mutableMapOf<String, Pair<Int, String>>()
    /** Envois et suppressions reçus, dans l'ordre. */
    val writes = mutableListOf<String>()
    private var version = 0

    fun store(path: String, ics: String) { objects[path] = ++version to ics }

    @Synchronized override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.path!!
        val current = objects[path]
        fun stale() = request.getHeader("If-Match")?.let { it != current?.let { c -> "\"${c.first}\"" } } == true ||
            (request.getHeader("If-None-Match") == "*" && current != null)
        return when (request.method) {
            "PUT" -> if (stale()) MockResponse().setResponseCode(412) else {
                store(path, request.body.readUtf8()); writes += "PUT $path"
                MockResponse().setResponseCode(if (current == null) 201 else 204).setHeader("ETag", "\"$version\"")
            }
            "DELETE" -> if (stale()) MockResponse().setResponseCode(412) else {
                objects.remove(path); writes += "DELETE $path"
                MockResponse().setResponseCode(if (current == null) 404 else 204)
            }
            "REPORT" -> {
                val asked = Regex("<d:href>(.*?)</d:href>").findAll(request.body.readUtf8()).map { it.groupValues[1] }
                MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml").setBody(
                    asked.joinToString("", """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">""", "</d:multistatus>") { h ->
                        val o = objects[h]
                        if (o == null) "<d:response><d:href>$h</d:href><d:status>HTTP/1.1 404 Not Found</d:status></d:response>"
                        else "<d:response><d:href>$h</d:href><d:propstat><d:prop><d:getetag>\"${o.first}\"</d:getetag>" +
                            "<c:calendar-data>${o.second.replace("&", "&amp;").replace("<", "&lt;")}</c:calendar-data></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"
                    },
                )
            }
            else -> MockResponse().setResponseCode(405)
        }
    }
}
