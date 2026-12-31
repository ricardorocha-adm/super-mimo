package com.supermimo.app;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Dialogo do Super MiMo:
 * - Mensagens do usuario: balao azul escuro a direita, com horario no canto.
 * - Respostas do MiMo: texto solto sobre o fundo escuro, sem balao, com o
 *   rosto do robo ao lado. Negrito e listas de verdade, sem asteriscos.
 */
public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {

    public interface OnAvatarClick {
        void onClick();
    }

    private static final int TYPE_USER = 1;
    private static final int TYPE_MIMO = 2;

    private final List<MemoryStore.ChatMessage> messages = new ArrayList<>();
    private OnAvatarClick avatarClick;

    public ChatAdapter() {
    }

    public void setOnAvatarClick(OnAvatarClick l) {
        avatarClick = l;
    }

    public void setMessages(List<MemoryStore.ChatMessage> list) {
        messages.clear();
        if (list != null) {
            messages.addAll(list);
        }
        notifyDataSetChanged();
    }

    public void addMessage(MemoryStore.ChatMessage msg) {
        messages.add(msg);
        notifyItemInserted(messages.size() - 1);
    }

    public List<MemoryStore.ChatMessage> getMessages() {
        return messages;
    }

    @Override
    public int getItemViewType(int position) {
        return "user".equals(messages.get(position).role) ? TYPE_USER : TYPE_MIMO;
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    @Override
    public VH onCreateViewHolder(ViewGroup parent, int viewType) {
        if (viewType == TYPE_USER) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_chat_user, parent, false);
            return new VH(v);
        } else {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_chat_mimo, parent, false);
            return new VH(v);
        }
    }

    @Override
    public void onBindViewHolder(VH holder, int position) {
        MemoryStore.ChatMessage m = messages.get(position);

        if (getItemViewType(position) == TYPE_USER) {
            holder.txtUser.setText(m.text);
            if (holder.txtUserTime != null) {
                holder.txtUserTime.setText(formatTime(m.timestamp));
            }
            return;
        }

        holder.txtMimo.setText(format(m.text));
        holder.avatar.setOnClickListener(v -> {
            if (avatarClick != null) {
                avatarClick.onClick();
            }
        });
    }

    private String formatTime(long timestamp) {
        if (timestamp <= 0) {
            return "";
        }
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", new Locale("pt", "BR"));
            return fmt.format(new Date(timestamp));
        } catch (Exception e) {
            return "";
        }
    }

    // ---------- Formatacao real do texto ----------
    private CharSequence format(String raw) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        if (raw == null) {
            return out;
        }

        String[] lines = raw.replace("\r", "").split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                out.append("\n");
            }

            String line = lines[i].trim();

            boolean header = false;
            while (line.startsWith("#")) {
                header = true;
                line = line.substring(1).trim();
            }

            if (line.startsWith("- ") || line.startsWith("* ")) {
                line = "• " + line.substring(2).trim();
            }

            int start = out.length();
            appendWithBold(out, line);
            if (header) {
                out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return out;
    }

    private void appendWithBold(SpannableStringBuilder out, String line) {
        int i = 0;
        while (i < line.length()) {
            int open = line.indexOf("**", i);
            if (open < 0) {
                out.append(line.substring(i));
                return;
            }
            int close = line.indexOf("**", open + 2);
            if (close < 0) {
                out.append(line.substring(i));
                return;
            }
            out.append(line.substring(i, open));
            int start = out.length();
            out.append(line.substring(open + 2, close));
            out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            i = close + 2;
        }
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView txtUser;
        TextView txtUserTime;
        TextView txtMimo;
        ImageView avatar;

        VH(View v) {
            super(v);
            txtUser = v.findViewById(R.id.txtUserMessage);
            txtUserTime = v.findViewById(R.id.txtUserTime);
            txtMimo = v.findViewById(R.id.txtMimoMessage);
            avatar = v.findViewById(R.id.imgMimoAvatar);
        }
    }
}
