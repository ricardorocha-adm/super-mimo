package com.supermimo.app;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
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
 * Adaptador dos resultados da busca global.
 * Mostra quem falou, quando, e o trecho com a palavra destacada.
 */
public class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.ResultHolder> {

    public interface OnResultClick {
        void onClick(int chatIndex);
    }

    public static class ResultItem {
        public int chatIndex;
        public MemoryStore.ChatMessage message;
    }

    private final List<ResultItem> items = new ArrayList<>();
    private String query = "";
    private final OnResultClick listener;

    public SearchAdapter(OnResultClick listener) {
        this.listener = listener;
    }

    public void setResults(List<ResultItem> results, String query) {
        items.clear();
        items.addAll(results);
        this.query = query;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ResultHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_search_result, parent, false);
        return new ResultHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ResultHolder holder, int position) {
        ResultItem item = items.get(position);
        Context ctx = holder.itemView.getContext();
        boolean isUser = "user".equals(item.message.role);

        holder.txtWho.setText(isUser ? "Você 💙" : "Mimo 🤖");
        holder.txtWho.setTextColor(ContextCompat.getColor(ctx, isUser ? R.color.ciano : R.color.azul));

        if (item.message.timestamp > 0) {
            SimpleDateFormat fmt = new SimpleDateFormat("dd/MM • HH:mm", new Locale("pt", "BR"));
            holder.txtWhen.setText(fmt.format(new Date(item.message.timestamp)));
            holder.txtWhen.setVisibility(View.VISIBLE);
        } else {
            holder.txtWhen.setVisibility(View.GONE);
        }

        holder.txtText.setText(highlight(item.message.text, query));

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onClick(item.chatIndex);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    /**
     * Destaca a palavra buscada dentro do texto (fundo ciano, texto escuro).
     */
    public static CharSequence highlight(String text, String query) {
        SpannableString span = new SpannableString(text);
        if (query == null || query.trim().isEmpty()) {
            return span;
        }
        String lowerText = text.toLowerCase();
        String lowerQuery = query.trim().toLowerCase();
        int idx = lowerText.indexOf(lowerQuery);
        while (idx >= 0) {
            int end = idx + lowerQuery.length();
            span.setSpan(new BackgroundColorSpan(0xFF00C2FF), idx, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            span.setSpan(new ForegroundColorSpan(0xFF0A0F1E), idx, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            span.setSpan(new StyleSpan(Typeface.BOLD), idx, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            idx = lowerText.indexOf(lowerQuery, end);
        }
        return span;
    }

    static class ResultHolder extends RecyclerView.ViewHolder {
        TextView txtWho;
        TextView txtWhen;
        TextView txtText;

        ResultHolder(@NonNull View itemView) {
            super(itemView);
            txtWho = itemView.findViewById(R.id.txtWho);
            txtWhen = itemView.findViewById(R.id.txtWhen);
            txtText = itemView.findViewById(R.id.txtText);
        }
    }
}
