package com.supermimo.app;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Adaptador da linha do tempo: cabecalhos de dia e cards de mensagem.
 */
public class TimelineAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnMessageClick {
        void onClick(int chatIndex);
    }

    public static class TimelineItem {
        public static final int TYPE_HEADER = 0;
        public static final int TYPE_MESSAGE = 1;

        public int type;
        public String dayLabel;
        public int count;
        public int chatIndex;
        public MemoryStore.ChatMessage message;
    }

    private final List<TimelineItem> items = new ArrayList<>();
    private final OnMessageClick listener;

    public TimelineAdapter(OnMessageClick listener) {
        this.listener = listener;
    }

    public void setItems(List<TimelineItem> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position).type;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TimelineItem.TYPE_HEADER) {
            View v = inflater.inflate(R.layout.item_timeline_header, parent, false);
            return new HeaderHolder(v);
        } else {
            View v = inflater.inflate(R.layout.item_timeline_message, parent, false);
            return new MessageHolder(v);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        TimelineItem item = items.get(position);

        if (holder instanceof HeaderHolder) {
            HeaderHolder h = (HeaderHolder) holder;
            h.txtDay.setText(item.dayLabel);
            h.txtCount.setText(item.count + (item.count == 1 ? " mensagem" : " mensagens"));
        } else if (holder instanceof MessageHolder) {
            MessageHolder m = (MessageHolder) holder;
            Context ctx = m.itemView.getContext();
            boolean isUser = "user".equals(item.message.role);

            m.txtWho.setText(isUser ? "Você 💙" : "Mimo 🤖");
            m.txtWho.setTextColor(ContextCompat.getColor(ctx, isUser ? R.color.ciano : R.color.azul));

            if (item.message.timestamp > 0) {
                SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", new Locale("pt", "BR"));
                m.txtWhen.setText(fmt.format(new Date(item.message.timestamp)));
                m.txtWhen.setVisibility(View.VISIBLE);
            } else {
                m.txtWhen.setVisibility(View.GONE);
            }

            m.txtText.setText(item.message.text);

            m.itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onClick(item.chatIndex);
                }
            });
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class HeaderHolder extends RecyclerView.ViewHolder {
        TextView txtDay;
        TextView txtCount;

        HeaderHolder(@NonNull View itemView) {
            super(itemView);
            txtDay = itemView.findViewById(R.id.txtDay);
            txtCount = itemView.findViewById(R.id.txtCount);
        }
    }

    static class MessageHolder extends RecyclerView.ViewHolder {
        TextView txtWho;
        TextView txtWhen;
        TextView txtText;

        MessageHolder(@NonNull View itemView) {
            super(itemView);
            txtWho = itemView.findViewById(R.id.txtWho);
            txtWhen = itemView.findViewById(R.id.txtWhen);
            txtText = itemView.findViewById(R.id.txtText);
        }
    }
}
