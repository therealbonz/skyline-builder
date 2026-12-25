package com.skylinebuilder.game.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.skylinebuilder.game.R
import com.skylinebuilder.game.databinding.ItemBuildingCardBinding
import com.skylinebuilder.game.game.CityEconomy
import com.skylinebuilder.game.game.NumberFormatter
import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityState

class BuildingShopAdapter(
    private val onSelect: (BuildingType) -> Unit
) : RecyclerView.Adapter<BuildingShopAdapter.CardViewHolder>() {

    private val items = BuildingType.entries
    private var state: CityState = CityState()
    private var selectedType: BuildingType? = null

    fun refresh(cityState: CityState, pendingBuild: BuildingType?) {
        state = cityState
        selectedType = pendingBuild
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CardViewHolder {
        val binding = ItemBuildingCardBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return CardViewHolder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: CardViewHolder, position: Int) {
        holder.bind(items[position])
    }

    inner class CardViewHolder(
        private val binding: ItemBuildingCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(type: BuildingType) {
            val ctx = binding.root.context
            val unlocked = CityEconomy.isUnlocked(type, state)
            val cost = CityEconomy.getBuildCost(type, state)
            val affordable = unlocked && state.cash >= cost
            val isSelected = selectedType == type

            binding.iconBuilding.buildingType = type
            binding.iconBuilding.isLocked = !unlocked
            binding.ivLock.visibility = if (unlocked) View.GONE else View.VISIBLE

            binding.tvName.text = type.displayName
            binding.tvRate.text = "+${NumberFormatter.formatRate(type.baseIncomePerSec)}"

            if (!unlocked) {
                binding.cardRoot.setBackgroundResource(R.drawable.bg_shop_card_locked)
                binding.tvCost.text = NumberFormatter.formatMoney(type.unlockLifetimeEarnings)
                binding.tvCost.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                binding.tvRate.alpha = 0.5f
                binding.tvName.alpha = 0.7f
            } else {
                binding.cardRoot.setBackgroundResource(
                    if (isSelected) R.drawable.bg_shop_card_selected else R.drawable.bg_shop_card
                )
                binding.tvCost.text = NumberFormatter.formatMoney(cost)
                binding.tvCost.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (affordable) R.color.text_primary else R.color.text_secondary
                    )
                )
                binding.tvRate.alpha = 1f
                binding.tvName.alpha = 1f
                binding.cardRoot.alpha = if (affordable || isSelected) 1f else 0.78f
            }

            binding.cardRoot.setOnClickListener {
                onSelect(type)
            }
        }
    }
}
