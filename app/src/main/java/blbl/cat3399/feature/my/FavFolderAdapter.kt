package blbl.cat3399.feature.my

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.R
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.model.FavFolder
import blbl.cat3399.core.ui.CardMotionEffects
import blbl.cat3399.core.ui.cloneInUserScale
import blbl.cat3399.databinding.ItemFavFolderBinding

class FavFolderAdapter(
    private val onClick: (position: Int, folder: FavFolder) -> Unit,
) : RecyclerView.Adapter<FavFolderAdapter.Vh>() {
    private val items = ArrayList<FavFolder>()
    private val rippleController = CardMotionEffects.DiagonalRippleController()

    init {
        setHasStableIds(true)
    }

    fun invalidateSizing() {
        if (itemCount <= 0) return
        notifyItemRangeChanged(0, itemCount)
    }

    fun submit(list: List<FavFolder>) {
        items.clear()
        items.addAll(list)
        rippleController.onSubmit()
        notifyDataSetChanged()
    }

    override fun getItemId(position: Int): Long = items[position].mediaId

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh {
        val binding =
            ItemFavFolderBinding.inflate(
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

    class Vh(private val binding: ItemFavFolderBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            CardMotionEffects.bindFocusCoverMotion(binding.root, binding.ivCover, enableZoom = false)
        }

        fun resetCoverMotion() {
            CardMotionEffects.resetFocusCoverMotion(binding.ivCover)
        }
        fun bind(item: FavFolder, onClick: (position: Int, folder: FavFolder) -> Unit) {
            binding.tvTitle.text = item.title
            binding.tvCount.text = binding.root.context.getString(R.string.my_fav_item_count_fmt, item.mediaCount)
            ImageLoader.loadInto(binding.ivCover, ImageUrl.cover(item.coverUrl))
            binding.root.setOnClickListener {
                val pos = bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION } ?: return@setOnClickListener
                onClick(pos, item)
            }
        }
    }
}
