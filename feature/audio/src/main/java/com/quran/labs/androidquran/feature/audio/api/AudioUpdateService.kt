package com.quran.labs.androidquran.feature.audio.api

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Url

interface AudioUpdateService {
  @GET("/data/api/audio_updates/audio_updates_v{revision}.json")
  suspend fun getUpdates(@Path("revision") revision: Int): AudioUpdates?

  @GET
  suspend fun getUpdatesAtUrl(@Url url: String): Response<AudioUpdates>
}
