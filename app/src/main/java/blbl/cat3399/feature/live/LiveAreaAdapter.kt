package blbl.cat3399.feature.live

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.model.LiveAreaParent
import blbl.cat3399.core.ui.CardMotionEffects
import blbl.cat3399.core.ui.cloneInUserScale
import blbl.cat3399.databinding.ItemLiveAreaBinding

class LiveAreaAdapter(
    private val onClick: (position: Int, area: LiveAreaParent.Child) -> Unit,
) : RecyclerView.Adapter<LiveAreaAdapter.Vh>() {
    private val items = ArrayList<LiveAreaParent.Child>()
    private val rippleController = CardMotionEffects.DiagonalRippleController()

    init {
        setHasStableIds(true)
    }

    fun invalidateSizing() {
        if (itemCount <= 0) return
        notifyItemRangeChanged(0, itemCount)
    }

    fun submit(list: List<LiveAreaParent.Child>) {
        items.clear()
        items.addAll(list)
        rippleController.onSubmit()
        notifyDataSetChanged()
    }

    override fun getItemId(position: Int): Long = items[position].id.toLong()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh {
        val binding =
            ItemLiveAreaBinding.inflate(
                LayoutInflater.from(parent.context).cloneInUserScale(parent.context),
                parent,
                false,
            )
        return Vh(binding)
    }

    override fun onBindViewHolder(holder: Vh, position: Int) = holder.bind(items[position], onClick)

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        rippleController.attach(recyclerView)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        rippleController.detach(recyclerView)
        super.onDetachedFromRecyclerView(recyclerView)
    }

    override fun onViewAttachedToWindow(holder: Vh) {
        super.onViewAttachedToWindow(holder)
        rippleController.onViewAttached(holder)
    }

    override fun onViewDetachedFromWindow(holder: Vh) {
        rippleController.reset(holder.itemView)
        holder.resetCoverMotion()
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewRecycled(holder: Vh) {
        rippleController.reset(holder.itemView)
        holder.resetCoverMotion()
        super.onViewRecycled(holder)
    }

    override fun getItemCount(): Int = items.size

    class Vh(private val binding: ItemLiveAreaBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            CardMotionEffects.bindFocusCoverMotion(binding.root, binding.ivCover, enableZoom = false)
        }

        fun resetCoverMotion() {
            CardMotionEffects.resetFocusCoverMotion(binding.ivCover)
        }
        fun bind(item: LiveAreaParent.Child, onClick: (position: Int, area: LiveAreaParent.Child) -> Unit) {
            binding.tvTitle.text = item.name
            binding.tvBadge.visibility = if (item.hot) View.VISIBLE else View.GONE
            ImageLoader.loadInto(binding.ivCover, ImageUrl.cover(item.coverUrl))
            binding.root.setOnClickListener {
                val pos = bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION } ?: return@setOnClickListener
                onClick(pos, item)
            }
        }
    }
}
