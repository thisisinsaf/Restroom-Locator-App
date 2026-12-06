package com.restroomfinder.app.domain.repository

import com.restroomfinder.app.domain.model.LocationDraft

interface DraftRepository {
    suspend fun loadDraft(userId: String): LocationDraft?
    suspend fun saveDraft(draft: LocationDraft)
    suspend fun clearDraft(userId: String)
    suspend fun enqueueOfflineSubmission(draft: LocationDraft)
}
