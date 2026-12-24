package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.NoteDto
import com.zolie.app.core.network.dto.NoteRequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PUT

interface NotesApi {
    @GET("notes")
    suspend fun listNotes(): List<NoteDto>

    @PUT("me/note")
    suspend fun setNote(@Body body: NoteRequestDto): NoteDto

    @DELETE("me/note")
    suspend fun removeNote(): Response<Unit>
}
