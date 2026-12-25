package com.turbotv.player

import android.content.Context
import com.turbotv.player.data.backup.BackupManager
import com.turbotv.player.data.db.ProfileEntity
import com.turbotv.player.data.db.TurboTvDatabase
import com.turbotv.player.data.network.CatalogSyncRepository
import com.turbotv.player.data.prefs.SettingsStore
import com.turbotv.player.player.TurboPlayerManager
import com.turbotv.player.translation.SpeechModelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val db = TurboTvDatabase.getInstance(context)
    val dao = db.dao()
    val settingsStore = SettingsStore(context)
    val syncRepository = CatalogSyncRepository(context, dao)
    val backupManager = BackupManager(context, dao, settingsStore)
    val modelManager = SpeechModelManager(context)
    val playerManager = TurboPlayerManager(context, modelManager)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            if (dao.getAllProfiles().isEmpty()) {
                val id = dao.insertProfile(
                    ProfileEntity(name = "الملف الرئيسي", avatarColorHex = 0xFF2563EB, isDefault = true)
                )
                settingsStore.setActiveProfile(id)
            }
            val s = settingsStore.getCurrent()
            CatalogSyncRepository.scheduleAutoRefresh(context, s.autoRefreshHours)
        }
    }
}
