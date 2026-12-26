package io.github.antonldev.radiodroid3

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonSyntaxException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FavouriteFoldersState(
    val folders: List<String> = emptyList(),
    val assignments: Map<String, String> = emptyMap()
)

interface FoldersBackingStore {
    fun readJson(): String?
    fun writeJson(json: String)
}

class PrefsFoldersBackingStore(
    private val prefs: SharedPreferences,
    private val key: String = KEY_FAVOURITE_FOLDERS
) : FoldersBackingStore {
    override fun readJson(): String? = prefs.getString(key, null)

    override fun writeJson(json: String) {
        prefs.edit().putString(key, json).apply()
    }

    companion object {
        const val KEY_FAVOURITE_FOLDERS = "favourite_folders_v1"
    }
}

/**
 * Manages named favorite folders and `stationUuid -> folder` assignments separately from the
 * station JSON list so M3U import/export, backups, and shortcuts remain unchanged.
 */
class FavouriteFolders(private val backingStore: FoldersBackingStore) {

    constructor(context: Context) : this(
        PrefsFoldersBackingStore(PreferenceManager.getDefaultSharedPreferences(context.applicationContext))
    )

    private val _state = MutableStateFlow(decode(backingStore.readJson()))
    val state: StateFlow<FavouriteFoldersState> = _state.asStateFlow()

    fun createFolder(rawName: String): Boolean {
        val name = rawName.trim()
        val current = _state.value
        if (name.isEmpty() || current.folders.any { it.equals(name, ignoreCase = true) }) {
            return false
        }
        updateState(current.copy(folders = current.folders + name))
        return true
    }

    fun renameFolder(oldName: String, rawNewName: String): Boolean {
        val newName = rawNewName.trim()
        val current = _state.value
        val valid = newName.isNotEmpty() &&
            oldName in current.folders &&
            current.folders.none { it != oldName && it.equals(newName, ignoreCase = true) }
        if (!valid) return false
        val updatedFolders = current.folders.map { if (it == oldName) newName else it }
        val updatedAssignments = current.assignments.mapValues { (_, folder) ->
            if (folder == oldName) newName else folder
        }
        updateState(FavouriteFoldersState(updatedFolders, updatedAssignments))
        return true
    }

    fun deleteFolder(name: String) {
        val current = _state.value
        if (name !in current.folders) return
        val updatedFolders = current.folders.filterNot { it == name }
        val updatedAssignments = current.assignments.filterValues { it != name }
        updateState(FavouriteFoldersState(updatedFolders, updatedAssignments))
    }

    fun assignStation(stationUuid: String, rawFolderName: String?) {
        if (stationUuid.isBlank()) return
        val folderName = rawFolderName?.trim()?.takeIf { it.isNotEmpty() }
        val current = _state.value
        val updatedFolders = if (folderName != null && folderName !in current.folders) {
            current.folders + folderName
        } else {
            current.folders
        }
        val updatedAssignments = current.assignments.toMutableMap().apply {
            if (folderName == null) remove(stationUuid) else put(stationUuid, folderName)
        }
        updateState(FavouriteFoldersState(updatedFolders, updatedAssignments))
    }

    private fun updateState(next: FavouriteFoldersState) {
        _state.value = next
        backingStore.writeJson(encode(next))
    }

    companion object {
        private const val FIELD_FOLDERS = "folders"
        private const val FIELD_ASSIGNMENTS = "assignments"

        internal fun encode(state: FavouriteFoldersState): String {
            val root = JsonObject()
            val foldersArr = JsonArray()
            state.folders.forEach { foldersArr.add(it) }
            val assignmentsObj = JsonObject()
            state.assignments.forEach { (uuid, folder) -> assignmentsObj.addProperty(uuid, folder) }
            root.add(FIELD_FOLDERS, foldersArr)
            root.add(FIELD_ASSIGNMENTS, assignmentsObj)
            return root.toString()
        }

        internal fun decode(json: String?): FavouriteFoldersState {
            if (json.isNullOrBlank()) return FavouriteFoldersState()
            return try {
                val root = JsonParser.parseString(json).asJsonObject
                val folders = decodeFolders(root.getAsJsonArray(FIELD_FOLDERS))
                val assignments = decodeAssignments(root.getAsJsonObject(FIELD_ASSIGNMENTS), folders)
                FavouriteFoldersState(folders = folders, assignments = assignments)
            } catch (_: JsonSyntaxException) {
                FavouriteFoldersState()
            } catch (_: IllegalStateException) {
                FavouriteFoldersState()
            }
        }

        private fun decodeFolders(arr: JsonArray?): MutableList<String> {
            val folders = mutableListOf<String>()
            if (arr == null) return folders
            for (element in arr) {
                if (!element.isJsonPrimitive) continue
                val name = element.asString.trim()
                if (name.isNotEmpty() && name !in folders) folders.add(name)
            }
            return folders
        }

        private fun decodeAssignments(
            obj: JsonObject?,
            folders: MutableList<String>
        ): Map<String, String> {
            val assignments = mutableMapOf<String, String>()
            if (obj == null) return assignments
            for ((uuid, value) in obj.entrySet()) {
                if (!value.isJsonPrimitive) continue
                val folder = value.asString.trim()
                if (uuid.isNotBlank() && folder.isNotEmpty()) {
                    assignments[uuid] = folder
                    if (folder !in folders) folders.add(folder)
                }
            }
            return assignments
        }
    }
}
