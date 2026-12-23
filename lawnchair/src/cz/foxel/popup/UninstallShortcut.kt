package cz.foxel.popup

import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.view.View
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_APPLICATION
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_TASK
import com.android.launcher3.R
import com.android.launcher3.SecondaryDropTarget
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.util.ApplicationInfoWrapper
import com.android.launcher3.views.ActivityContext

/** Položka „Odinstalovat“ v nabídce po podržení ikony. U systémových aplikací se neukazuje. */
class UninstallShortcut(
    private val target: ActivityContext,
    private val info: ItemInfo,
    view: View,
) : SystemShortcut<ActivityContext>(
    R.drawable.ic_uninstall_no_shadow,
    R.string.uninstall_drop_target_label,
    target,
    info,
    view,
) {
    override fun onClick(view: View) {
        if (SecondaryDropTarget.performUninstall(view.context, component(view), info) != null) {
            AbstractFloatingView.closeAllOpenViews(target)
        }
    }

    private fun component(view: View): ComponentName? {
        if (info.itemType != ITEM_TYPE_APPLICATION && info.itemType != ITEM_TYPE_TASK) return null
        val intent = info.intent ?: return null
        val activity = view.context.getSystemService(LauncherApps::class.java)?.resolveActivity(intent, info.user)
        return activity?.takeIf { it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0 }?.componentName
    }

    companion object {
        val FACTORY = SystemShortcut.Factory { target: ActivityContext, info: ItemInfo, view: View ->
            val packageName = info.targetComponent?.packageName ?: return@Factory null
            if (ApplicationInfoWrapper(target.asContext(), packageName, info.user).isSystem()) return@Factory null
            UninstallShortcut(target, info, view)
        }
    }
}
