package app.lawnchair.search.algorithms.engine.provider

import android.content.Context
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.search.algorithms.engine.SearchProvider
import app.lawnchair.search.algorithms.engine.SearchResult
import cz.foxel.search.SystemSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

object SettingsSearchProvider : SearchProvider {

    override val id: String = "settings"

    override fun search(
        context: Context,
        query: String,
    ): Flow<List<SearchResult>> = flow {
        // We get the preference manager instance when needed, using the passed context.
        val prefs = PreferenceManager.getInstance(context)
        val prefs2 = PreferenceManager2.getInstance(context)

        if (query.isBlank() || !prefs.searchResultSettingsEntry.get()) {
            emit(emptyList())
            return@flow
        }

        val maxResults = prefs2.maxSettingsEntryResultCount.firstCached()
        val settingsInfoList = SystemSettings.find(query, maxResults)

        val searchResults = settingsInfoList.map { settingInfo ->
            SearchResult.Setting(data = settingInfo)
        }
        emit(searchResults)
    }
}
