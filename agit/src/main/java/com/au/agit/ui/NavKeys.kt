package com.au.agit.ui

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable data object HomeKey : AGitPage
@Serializable data class RepositoryKey(val projectId: String, val directory: String = "") : AGitPage
@Serializable data class CommitKey(val projectId: String) : AGitPage
@Serializable data class DiffKey(val projectId: String, val path: String, val oldPath: String? = null) : AGitPage
@Serializable data class TokenKey(val groupId: String? = null, val cloneAfterSave: Boolean = false) : AGitPage
@Serializable data class CloneKey(val groupId: String? = null, val projectId: String = UUID.randomUUID().toString()) : AGitPage
@Serializable data class AuthorKey(val tokenGroupSetup: Boolean = false, val cloneAfterSave: Boolean = false) : AGitPage
@Serializable data object LogsKey : AGitPage
@Serializable data object SettingsKey : AGitPage
@Serializable data object LanguageKey : AGitPage
@Serializable data class LogFileKey(val name: String) : AGitPage
@Serializable data object ThemeKey : AGitPage
@Serializable data class MediaKey(val projectId: String, val path: String) : AGitPage
