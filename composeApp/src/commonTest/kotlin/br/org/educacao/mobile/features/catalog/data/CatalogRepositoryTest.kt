package br.org.educacao.mobile.features.catalog.data

import br.org.educacao.mobile.core.config.AppConfig
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogRepositoryTest {

    private fun repository(handler: MockEngine) =
        KtorCatalogRepository(createHttpClient(AppConfig.default(), handler))

    private fun MockRequestHandleScope.json(content: String) =
        respond(content, headers = headersOf(HttpHeaders.ContentType, "application/json"))

    @Test
    fun coursesSendsFiltersAndParsesPage() = runTest {
        val repo = repository(MockEngine { request ->
            assertEquals("/api/v1/courses", request.url.encodedPath)
            assertEquals("kotlin", request.url.parameters["query"])
            assertEquals("programacao", request.url.parameters["category"])
            assertEquals("BEGINNER", request.url.parameters["level"])
            assertEquals("title", request.url.parameters["sort"])
            assertEquals("0", request.url.parameters["page"])
            assertEquals("20", request.url.parameters["size"])
            json(
                """{"items":[{"id":"11111111-1111-1111-1111-111111111111","slug":"kotlin-basico","title":"Kotlin Básico","description":null,"level":"BEGINNER","workloadHours":12,"coverUrl":null,"ownerId":"22222222-2222-2222-2222-222222222222","status":"PUBLISHED","version":3}],"total":1,"page":0,"size":20}""",
            )
        })
        val result = repo.courses(query = "kotlin", category = "programacao", level = CourseLevel.BEGINNER, sort = CourseSort.TITLE)
        assertTrue(result is ApiResult.Success)
        assertEquals(1, result.value.items.size)
        assertEquals(1L, result.value.total)
        val course = result.value.items.first()
        assertEquals("kotlin-basico", course.slug)
        assertNull(course.description)
        assertEquals("PUBLISHED", course.status)
        assertEquals(3, course.version)
    }

    @Test
    fun courseDetailParsesModulesLessonsAndBlocks() = runTest {
        val repo = repository(MockEngine { request ->
            assertEquals("/api/v1/courses/kotlin-basico", request.url.encodedPath)
            json(
                """{"id":"11111111-1111-1111-1111-111111111111","slug":"kotlin-basico","title":"Kotlin Básico","description":"Do zero","level":"BEGINNER","workloadHours":12,"coverUrl":null,"categorySlug":"programacao","ownerId":"22222222-2222-2222-2222-222222222222","status":"PUBLISHED","version":3,"objectives":["Aprender sintaxe"],"prerequisites":[],"tags":[{"id":"33333333-3333-3333-3333-333333333333","slug":"kotlin","name":"Kotlin"}],"modules":[{"id":"44444444-4444-4444-4444-444444444444","title":"Intro","position":0,"version":1,"lessons":[{"id":"55555555-5555-5555-5555-555555555555","title":"Olá, mundo","position":0,"kind":"TEXT","version":1,"blocks":[{"id":"66666666-6666-6666-6666-666666666666","kind":"MARKDOWN","content":"# Olá","position":0}]}]}],"scheduledAt":null}""",
            )
        })
        val result = repo.course("kotlin-basico")
        assertTrue(result is ApiResult.Success)
        val detail = result.value
        assertEquals("programacao", detail.categorySlug)
        assertEquals(listOf("Aprender sintaxe"), detail.objectives)
        assertEquals(1, detail.tags.size)
        assertEquals("Kotlin", detail.tags.first().name)
        val lesson = detail.modules.first().lessons.first()
        assertEquals("TEXT", lesson.kind)
        assertEquals("# Olá", lesson.blocks.first().content)
        assertEquals("MARKDOWN", lesson.blocks.first().kind)
        assertNull(detail.scheduledAt)
    }

    @Test
    fun categoriesAndTagsParse() = runTest {
        val repo = repository(MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/categories" -> json("""[{"id":"1","slug":"programacao","name":"Programação"}]""")
                "/api/v1/tags" -> json("""[{"id":"2","slug":"kotlin","name":"Kotlin"}]""")
                else -> respondError(HttpStatusCode.NotFound)
            }
        })
        val categories = repo.categories()
        assertTrue(categories is ApiResult.Success)
        assertEquals("Programação", categories.value.first().name)
        val tags = repo.tags()
        assertTrue(tags is ApiResult.Success)
        assertEquals("kotlin", tags.value.first().slug)
    }

    @Test
    fun unknownSlugMapsToHttp404() = runTest {
        val repo = repository(MockEngine { respondError(HttpStatusCode.NotFound) })
        val result = repo.course("inexistente")
        assertEquals(ApiResult.Failure(ApiError.Http(404)), result)
    }

    @Test
    fun invalidJsonMapsToSerializationError() = runTest {
        val repo = repository(MockEngine { json("""{"items": "não é lista"}""") })
        val result = repo.courses()
        assertEquals(ApiResult.Failure(ApiError.Serialization), result)
    }
}
