package blbl.cat3399.feature.settings

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.databinding.ItemSettingsLeftBinding

class SettingsLeftAdapter(
    private val onClick: (Int) -> Unit,
) : RecyclerView.Adapter<SettingsLeftAdapter.Vh>() {
    private val items = ArrayList<String>()
    private var selected = 0

    init {
        setHasStableIds(true)
    }

    fun submit(list: List<String>, selected: Int) {
        items.clear()
        items.addAll(list)
        this.selected = selected.coerceIn(0, (items.lastIndex).coerceAtLeast(0))
        notifyDataSetChanged()
    }

    fun setSelected(position: Int) {
        if (position !in items.indices || position == selected) return
        val oldSelected = selected
        selected = position
        if (oldSelected in items.indices) notifyItemChanged(oldSelected, PAYLOAD_SELECTION)
        notifyItemChanged(position, PAYLOAD_SELECTION)
    }

    override fun getItemId(position: Int): Long {
        return items.getOrNull(position)?.hashCode()?.toLong() ?: RecyclerView.NO_ID
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh {
        val binding = ItemSettingsLeftBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Vh(binding)
    }

    override fun onBindViewHolder(holder: Vh, position: Int) {
        holder.bind(items[position], position == selected) {
            val clickedPosition = holder.bindingAdapterPosition
            if (clickedPosition == RecyclerView.NO_POSITION) return@bind

            onClick(clickedPosition)
        }
    }

    override fun onBindViewHolder(holder: Vh, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_SELECTION)) {
            holder.bindSelectionOnly(position == selected)
            return
        }
        onBindViewHolder(holder, position)
    }

    override fun getItemCount(): Int = items.size

    class Vh(private val binding: ItemSettingsLeftBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(text: String, selected: Boolean, onSelect: () -> Unit) {
            binding.tvTitle.text = text
            binding.root.isSelected = selected
            binding.root.setOnClickListener { onSelect() }
            binding.root.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus && !binding.root.isSelected && BiliClient.prefs.tabSwitchFollowsFocus) {
                    onSelect()
                }
            }
        }

        fun bindSelectionOnly(selected: Boolean) {
            binding.root.isSelected = selected
        }
    }

    companion object {
        private const val PAYLOAD_SELECTION = "selection"
    }
}
