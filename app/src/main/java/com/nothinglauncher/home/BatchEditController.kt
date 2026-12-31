package com.nothinglauncher.home

/**
 * Nothing OS 5 **Home Screen Batch Editing** atomic selection & action planner.
 *
 * Isolates multi-select state transitions (move items across pages, group into a new folder, or
 * remove selected items atomically) from Launcher3's drag/cell views so every invariant is unit-testable.
 */
class BatchEditController {

    data class SelectedItem(
        val id: Long,
        val screenId: Int,
        val cellX: Int,
        val cellY: Int,
        val spanX: Int = 1,
        val spanY: Int = 1,
        val title: String = "",
    )

    sealed class BatchPlan {
        data class MoveToPage(val itemIds: List<Long>, val targetScreenId: Int) : BatchPlan()
        data class GroupIntoFolder(val itemIds: List<Long>, val folderTitle: String, val targetScreenId: Int, val anchorX: Int, val anchorY: Int) : BatchPlan()
        data class RemoveItems(val itemIds: List<Long>) : BatchPlan()
        data object NoOp : BatchPlan()
    }

    private val selected = LinkedHashMap<Long, SelectedItem>()

    val isActive: Boolean get() = selected.isNotEmpty()
    val count: Int get() = selected.size
    val items: List<SelectedItem> get() = selected.values.toList()

    fun toggle(item: SelectedItem): Boolean {
        return if (selected.containsKey(item.id)) {
            selected.remove(item.id)
            false
        } else {
            selected[item.id] = item
            true
        }
    }

    fun isSelected(id: Long): Boolean = selected.containsKey(id)

    fun clear() {
        selected.clear()
    }

    /** Produces an atomic move-to-page plan and clears selection on commit. */
    fun planMoveToPage(targetScreenId: Int): BatchPlan {
        if (selected.isEmpty() || targetScreenId < 0) return BatchPlan.NoOp
        val ids = selected.keys.toList()
        return BatchPlan.MoveToPage(ids, targetScreenId)
    }

    /** Groups 2+ single-cell items into a new folder anchored at the first selected item's slot. */
    fun planGroupIntoFolder(title: String = "Folder"): BatchPlan {
        val eligible = selected.values.filter { it.spanX == 1 && it.spanY == 1 }
        if (eligible.size < 2) return BatchPlan.NoOp
        val anchor = eligible.first()
        val safeTitle = title.trim().ifBlank { "Folder" }.take(24)
        return BatchPlan.GroupIntoFolder(
            itemIds = eligible.map { it.id },
            folderTitle = safeTitle,
            targetScreenId = anchor.screenId,
            anchorX = anchor.cellX,
            anchorY = anchor.cellY,
        )
    }

    /** Produces an atomic removal plan (UI confirms before executing). */
    fun planRemoveSelected(): BatchPlan {
        if (selected.isEmpty()) return BatchPlan.NoOp
        return BatchPlan.RemoveItems(selected.keys.toList())
    }
}
