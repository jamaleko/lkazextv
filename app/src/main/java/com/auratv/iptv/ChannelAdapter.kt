package com.auratv.iptv
import android.view.*; import android.widget.*; import androidx.recyclerview.widget.RecyclerView; import com.bumptech.glide.Glide
class ChannelAdapter(private var items: List<Channel>, private val onClick: (Channel) -> Unit) : RecyclerView.Adapter<ChannelAdapter.ViewHolder>() {
class ViewHolder(v: View) : RecyclerView.ViewHolder(v) { val ivLogo: ImageView = v.findViewById(R.id.ivLogo); val tvName: TextView = v.findViewById(R.id.tvChannelName) }
override fun onCreateViewHolder(p: ViewGroup, t: Int) = ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_channel, p, false))
override fun onBindViewHolder(h: ViewHolder, pos: Int) { val ch = items[pos]; h.tvName.text = ch.name; Glide.with(h.itemView.context).load(ch.logoUrl).placeholder(android.R.drawable.ic_media_play).error(android.R.drawable.ic_media_play).into(h.ivLogo); h.itemView.setOnClickListener { onClick(ch) } }
override fun getItemCount() = items.size
fun updateData(n: List<Channel>) { items = n; notifyDataSetChanged() } }