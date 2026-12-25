package blbl.cat3399.feature.dynamic

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.ThemeColor
import blbl.cat3399.core.ui.cloneInUserScale
import blbl.cat3399.databinding.ItemFollowingBinding
import com.google.android.material.R as MaterialR

class FollowingAdapter(
    private val onClick: (FollowingUi) -> Unit,
) : RecyclerView.Adapter<FollowingAdapter.Vh>() {
    data class FollowingUi(
        val mid: Long,
        val name: String,
        val avatarUrl: String?,
        val showRecentUpdateDot: Boolean = false,
        val isAll: Boolean = false,
    )

    private val items = ArrayList<FollowingUi>()
    private var selectedMid: Long = MID_ALL

    init {
        setHasStableIds(true)
    }

    fun invalidateSizing() {
        if (itemCount <= 0) return
        notifyItemRangeChanged(0, itemCount)
    }

    fun submit(list: List<FollowingUi>, selected: Long = MID_ALL) {
        val prevSelected = selectedMid
        val sameItems =
            items.size == list.size &&
                items.indices.all { idx -> items[idx] == list[idx] }

        selectedMid = selected
        if (sameItems) {
            val prevPos = items.indexOfFirst { it.mid == prevSelected }
            val newPos = items.indexOfFirst { it.mid == selectedMid }
            if (prevPos >= 0) notifyItemChanged(prevPos, PAYLOAD_SELECTION)
            if (newPos >= 0 && newPos != prevPos) notifyItemChanged(newPos, PAYLOAD_SELECTION)
            return
        }

        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemId(position: Int): Long = items[position].mid

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh {
        val binding =
            ItemFollowingBinding.inflate(
                LayoutInflater.from(parent.context).cloneInUserScale(parent.context),
                parent,
                false,
            )
        return Vh(binding)
    }

    override fun onBindViewHolder(holder: Vh, position: Int) =
        holder.bind(items[position], items[position].mid == selectedMid, onClick)

    override fun onBindViewHolder(holder: Vh, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_SELECTION)) {
            holder.bindSelectionOnly(items[position], items[position].mid == selectedMid)
            return
        }
        onBindViewHolder(holder, position)
    }

    override fun getItemCount(): Int = items.size

    class Vh(private val binding: ItemFollowingBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: FollowingUi, selected: Boolean, onClick: (FollowingUi) -> Unit) {
            binding.tvName.text = item.name
            binding.ivAvatar.isDuplicateParentStateEnabled = false
            if (item.isAll) {
                binding.ivAvatar.setImageResource(blbl.cat3399.R.drawable.ic_all)
            } else {
                binding.ivAvatar.imageTintList = null
                ImageLoader.loadInto(binding.ivAvatar, ImageUrl.avatar(item.avatarUrl))
            }
            binding.vAvatarUpdateDot.isVisible = !item.isAll && item.showRecentUpdateDot
            bindSelectionOnly(item, selected)
            binding.root.setOnClickListener { onClick(item) }
            binding.root.setOnFocusChangeListener { _, hasFocus ->
                applyVisualColors(item = item, selected = binding.root.isSelected, focused = hasFocus)
                if (hasFocus && !binding.root.isSelected && BiliClient.prefs.tabSwitchFollowsFocus) {
                    onClick(item)
                }
            }
        }

        fun bindSelectionOnly(item: FollowingUi, selected: Boolean) {
            binding.vSelected.visibility = android.view.View.GONE
            binding.root.isSelected = selected
            applyVisualColors(item = item, selected = selected, focused = binding.root.isFocused)
        }

        private fun applyVisualColors(item: FollowingUi, selected: Boolean, focused: Boolean) {
            val ctx = binding.root.context
            val color =
                when {
                    focused -> 0xFF111113.toInt()
                    selected -> ThemeColor.resolve(ctx, MaterialR.attr.colorOnSurface, blbl.cat3399.R.color.blbl_text)
                    else -> ThemeColor.resolve(ctx, android.R.attr.textColorSecondary, blbl.cat3399.R.color.blbl_text_secondary)
                }
            binding.tvName.setTextColor(color)
            if (item.isAll) {
                binding.ivAvatar.imageTintList = ColorStateList.valueOf(color)
            }
        }
    }

    companion object {
        const val MID_ALL: Long = -1L
        private const val PAYLOAD_SELECTION = "selection"
    }
}
