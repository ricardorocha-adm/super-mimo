package com.supermimo.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Itens da linha do tempo do Super MiMo.
 * Identidade Blue Dark: sem emojis coloridos, apenas texto limpo e icones
 * monocromaticos definidos no layout.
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

    public void setItems(List<TimelineItem> list) {
        items.clear();
        if (list != null) {
            items.addAll(list);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position).type;
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (viewType == TimelineItem.TYPE_HEADER) {
            View v = inf.inflate(R.layout.item_timeline_header, parent, false);
            return new HeaderVH(v);
        } else {
            View v = inf.inflate(R.layout.item_timeline_message, parent, false);
            return new MessageVH(v);
        }
    }

    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
        TimelineItem item = items.get(position);

        if (holder instanceof HeaderVH) {
            HeaderVH h = (HeaderVH) holder;
            h.txtDay.setText(item.dayLabel);
            h.txtCount.setText(item.count + (item.count == 1 ? " mensagem" : " mensagens"));
            return;
        }

        MessageVH m = (MessageVH) holder;
        MemoryStore.ChatMessage msg = item.message;
        boolean isUser = msg != null && "user".equals(msg.role);

        m.txtAuthor.setText(isUser ? "Você" : "MiMo");

        if (msg != null && msg.timestamp > 0) {
            SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", new Locale("pt", "BR"));
            m.txtTime.setText(fmt.format(new Date(msg.timestamp)));
        } else {
            m.txtTime.setText("");
        }

        m.txtPreview.setText(preview(msg != null ? msg.text : ""));

        final int index = item.chatIndex;
        m.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onClick(index);
            }
        });
    }

    private String preview(String raw) {
        if (raw == null) {
            return "";
        }
        String clean = raw.replace("\n", " ").trim();
        if (clean.length() > 120) {
            return clean.substring(0, 120) + "...";
        }
        return clean;
    }

    static class HeaderVH extends RecyclerView.ViewHolder {
        TextView txtDay;
        TextView txtCount;

        HeaderVH(View v) {
            super(v);
            txtDay = v.findViewById(R.id.txtDay);
            txtCount = v.findViewById(R.id.txtDayCount);
        }
    }

    static class MessageVH extends RecyclerView.ViewHolder {
        TextView txtAuthor;
        TextView txtTime;
        TextView txtPreview;

        MessageVH(View v) {
            super(v);
            txtAuthor = v.findViewById(R.id.txtAuthor);
            txtTime = v.findViewById(R.id.txtTime);
            txtPreview = v.findViewById(R.id.txtPreview);
        }
    }
}
