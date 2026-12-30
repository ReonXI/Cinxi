package com.cinxi.app.features.contacts.data.model

import com.cinxi.app.features.contacts.domain.ContactPhone

data class CuteContactEntity(
    val id: Long,
    val displayName: String,
    val thumbnail: String?,
    val photo: String?,
    val isFavorite: Boolean,
    val accountName: String,
    val phoneNumbers: List<ContactPhone>,
    val groupTitle: String? = null
)
