package com.example.myexpenses.data

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.myexpenses.R
import java.util.Locale

class TransactionAdapter(
    private var transactions: List<TransactionEntity> = emptyList(),
    private val onItemClick: ((TransactionEntity) -> Unit)? = null
) : RecyclerView.Adapter<TransactionAdapter.TransactionViewHolder>() {

    fun updateList(newList: List<TransactionEntity>) {
        transactions = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransactionViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_transaction, parent, false)
        return TransactionViewHolder(view)
    }

    override fun onBindViewHolder(holder: TransactionViewHolder, position: Int) {
        val item = transactions[position]
        holder.bind(item)
    }

    override fun getItemCount(): Int = transactions.size

    inner class TransactionViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val providerBadge: TextView = itemView.findViewById(R.id.item_provider_badge)
        private val categoryBadge: TextView = itemView.findViewById(R.id.item_category_badge)
        private val dateTimeText: TextView = itemView.findViewById(R.id.item_datetime_text)
        private val reasonText: TextView = itemView.findViewById(R.id.item_reason_text)
        private val amountText: TextView = itemView.findViewById(R.id.item_amount_text)
        private val partyText: TextView = itemView.findViewById(R.id.item_party_text)
        private val feeRefText: TextView = itemView.findViewById(R.id.item_fee_ref_text)

        fun bind(item: TransactionEntity) {
            providerBadge.text = item.provider
            categoryBadge.text = item.category
            reasonText.text = item.reason

            // Format date & time
            val dateStr = if (item.transactionDate.isNotEmpty()) item.transactionDate else ""
            val timeStr = if (item.transactionTime.isNotEmpty()) item.transactionTime else ""
            dateTimeText.text = when {
                dateStr.isNotEmpty() && timeStr.isNotEmpty() -> "$dateStr • $timeStr"
                dateStr.isNotEmpty() -> dateStr
                else -> ""
            }

            // Party (Sender or Recipient)
            partyText.text = if (item.party.isNotEmpty()) item.party else "Self"

            // Amount formatting & colors
            val formattedAmount = String.format(Locale.US, "%,.2f", item.amount)
            when {
                item.isSelfTransfer -> {
                    amountText.text = "↔ Ksh $formattedAmount"
                    amountText.setTextColor(Color.parseColor("#B388FF")) // Purple
                    categoryBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#7E57C2"))
                }
                item.isIncome -> {
                    amountText.text = "+ Ksh $formattedAmount"
                    amountText.setTextColor(Color.parseColor("#4CAF50")) // Green
                    categoryBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2E7D32"))
                }
                else -> {
                    amountText.text = "- Ksh $formattedAmount"
                    amountText.setTextColor(Color.parseColor("#EF5350")) // Red
                    categoryBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#3B84F1"))
                }
            }

            // Fee & Ref code
            val feeFormatted = String.format(Locale.US, "%,.2f", item.fee)
            val feePart = if (item.fee > 0.0) "Fee: Ksh $feeFormatted" else "No Fee"
            val refPart = if (item.txCode.isNotEmpty()) " • ${item.txCode}" else ""
            feeRefText.text = "$feePart$refPart"

            itemView.setOnClickListener {
                onItemClick?.invoke(item)
            }
        }
    }
}