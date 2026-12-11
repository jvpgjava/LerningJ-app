package br.org.educacao.mobile.features.catalog.data

import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.bodyChecked
import br.org.educacao.mobile.core.network.runApi
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter

/** Catálogo público: sem JWT (GET /api/v1/courses, /courses/{slug}, /categories, /tags). */
interface CatalogRepository {
    suspend fun courses(
        query: String? = null,
        category: String? = null,
        tag: String? = null,
        level: CourseLevel? = null,
        sort: CourseSort = CourseSort.CREATED_AT,
        page: Int = 0,
        size: Int = 20,
    ): ApiResult<PageResponse<CourseSummary>>

    suspend fun course(slug: String): ApiResult<CourseDetail>

    suspend fun categories(): ApiResult<List<Category>>

    suspend fun tags(): ApiResult<List<Tag>>
}

class KtorCatalogRepository(private val client: HttpClient) : CatalogRepository {
    override suspend fun courses(
        query: String?,
        category: String?,
        tag: String?,
        level: CourseLevel?,
        sort: CourseSort,
        page: Int,
        size: Int,
    ): ApiResult<PageResponse<CourseSummary>> = runApi {
        client.get("/api/v1/courses") {
            query?.takeIf { it.isNotBlank() }?.let { parameter("query", it) }
            category?.let { parameter("category", it) }
            tag?.let { parameter("tag", it) }
            level?.let { parameter("level", it.apiValue) }
            parameter("sort", sort.apiValue)
            parameter("page", page)
            parameter("size", size)
        }.bodyChecked()
    }

    override suspend fun course(slug: String): ApiResult<CourseDetail> = runApi {
        client.get("/api/v1/courses/$slug").bodyChecked()
    }

    override suspend fun categories(): ApiResult<List<Category>> = runApi {
        client.get("/api/v1/categories").bodyChecked()
    }

    override suspend fun tags(): ApiResult<List<Tag>> = runApi {
        client.get("/api/v1/tags").bodyChecked()
    }
}
