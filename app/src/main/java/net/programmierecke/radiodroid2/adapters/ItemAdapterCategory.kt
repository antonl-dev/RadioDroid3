package net.programmierecke.radiodroid2.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.data.DataCategory

class ItemAdapterCategory(private val resourceId: Int) :
    RecyclerView.Adapter<ItemAdapterCategory.CategoryViewHolder>() {

    fun interface CategoryClickListener {
        fun onCategoryClick(category: DataCategory)
    }

    private var categoriesList: List<DataCategory> = emptyList()
    private var categoryClickListener: CategoryClickListener? = null

    inner class CategoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView), View.OnClickListener {
        var textViewName: TextView = itemView.findViewById(R.id.textViewTop)
        var textViewCount: TextView = itemView.findViewById(R.id.textViewBottom)
        var iconView: ImageView = itemView.findViewById(R.id.iconCategoryViewIcon)

        init {
            itemView.setOnClickListener(this)
        }

        override fun onClick(view: View) {
            val pos = bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                categoryClickListener?.onCategoryClick(categoriesList[pos])
            }
        }
    }

    fun setCategoryClickListener(categoryClickListener: CategoryClickListener?) {
        this.categoryClickListener = categoryClickListener
    }

    fun updateList(categoriesList: List<DataCategory>) {
        this.categoriesList = categoriesList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CategoryViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val v = inflater.inflate(resourceId, parent, false)
        return CategoryViewHolder(v)
    }

    override fun onBindViewHolder(holder: CategoryViewHolder, position: Int) {
        val category = categoriesList[position]

        holder.textViewName.text = category.Label ?: category.Name
        category.Icon?.let {
            holder.iconView.setImageDrawable(it)
        }
        holder.textViewCount.text = category.UsedCount.toString()
    }

    override fun getItemCount(): Int {
        return categoriesList.size
    }
}
