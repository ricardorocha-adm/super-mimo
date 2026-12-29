package com.supermimo.app;

import android.graphics.Color;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * Monta os baloes de conversa na tela.
 * Suas mensagens: laranja, direita. Mensagens do MiMo: cinza, esquerda.
 */
public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.MessageHolder> {

    private final List<MemoryStore.ChatMessage> messages = new ArrayList<>();

    public void addMessage(MemoryStore.ChatMessage message) {
        messages.add(message);
        notifyItemInserted(messages.size() - 1);
    }

    public void setMessages(List<MemoryStore.ChatMessage> list) {
        messages.clear();
        messages.addAll(list);
        notifyDataSetChanged();
    }

    public List<MemoryStore.ChatMessage> getMessages() {
        return messages;
    }

    @NonNull
    @Override
    public MessageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_message, parent, false);
        return new MessageHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MessageHolder holder, int position) {
        MemoryStore.ChatMessage message = messages.get(position);
        holder.txtMessage.setText(message.text);

        boolean isUser = "user".equals(message.role);
        LinearLayout.LayoutParams params =
                (LinearLayout.LayoutParams) holder.txtMessage.getLayoutParams();

        if (isUser) {
            // Sua mensagem: laranja, alinhada a direita
            params.gravity = Gravity.END;
            holder.txtMessage.setBackgroundResource(R.drawable.bg_bubble_user);
            holder.txtMessage.setTextColor(Color.parseColor("#FFFFFF"));
        } else {
            // Resposta do MiMo: cinza claro, alinhada a esquerda
            params.gravity = Gravity.START;
            holder.txtMessage.setBackgroundResource(R.drawable.bg_bubble_mimo);
            holder.txtMessage.setTextColor(Color.parseColor("#1C1C1E"));
        }
        holder.txtMessage.setLayoutParams(params);
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    static class MessageHolder extends RecyclerView.ViewHolder {
        TextView txtMessage;

        MessageHolder(@NonNull View itemView) {
            super(itemView);
            txtMessage = itemView.findViewById(R.id.txtMessage);
        }
    }
}
