package com.supermimo.app;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Busca nas conversas do Super MiMo.
 * Identidade Blue Dark: icones monocromaticos, sem emojis coloridos.
 * Os cartoes de resultado sao montados aqui mesmo, sem depender de outros
 * arquivos de layout — assim o build nunca quebra por causa de um id faltando.
 */
public class SearchActivity extends AppCompatActivity {

    private MemoryStore store;
    private EditText edtSearch;
    private TextView txtResultCount;
    private LinearLayout listResults;
    private ImageView btnClear;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        store = new MemoryStore(this);

        edtSearch = findViewById(R.id.edtSearch);
        txtResultCount = findViewById(R.id.txtResultCount);
        listResults = findViewById(R.id.listResults);
        btnClear = findViewById(R.id.btnClearSearch);
        ImageView btnBack = findViewById(R.id.btnSearchBack);

        btnBack.setOnClickListener(v -> finish());
        btnClear.setOnClickListener(v -> edtSearch.setText(""));

        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                search(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        showInitialHint();
        edtSearch.requestFocus();
    }

    // ==================== BUSCA ====================

    private void search(String rawTerm) {
        listResults.removeAllViews();

        String term = rawTerm == null ? "" : rawTerm.trim();

        if (term.isEmpty()) {
            btnClear.setVisibility(View.GONE);
            showInitialHint();
            return;
        }

        btnClear.setVisibility(View.VISIBLE);

        List<MemoryStore.ChatMessage> all;
        try {
            all = store.loadChat();
        } catch (Exception e) {
            all = null;
        }

        if (all == null || all.isEmpty()) {
            txtResultCount.setText("Nenhum resultado para \"" + term + "\"");
            addEmptyCard("Nenhuma conversa guardada ainda. Volte ao início e vamos começar a nossa história.");
            return;
        }

        Locale ptBr = new Locale("pt", "BR");
        String lowerTerm = term.toLowerCase(ptBr);
        int found = 0;

        for (int i = all.size() - 1; i >= 0; i--) {
            MemoryStore.ChatMessage m = all.get(i);
            if (m == null || m.text == null) {
                continue;
            }
            if (cleanText(m.text).toLowerCase(ptBr).contains(lowerTerm)) {
                addResultCard(m, term);
                found++;
            }
        }

        if (found == 0) {
            txtResultCount.setText("Nenhum resultado para \"" + term + "\"");
            addEmptyCard("Não encontrei nada com essa palavra. Tente outro termo.");
        } else {
            txtResultCount.setText(found + (found == 1 ? " resultado para " : " resultados para ")
                    + "\"" + term + "\"");
        }
    }

    private void showInitialHint() {
        listResults.removeAllViews();
        txtResultCount.setText("Digite uma palavra para começar");

        int total = 0;
        try {
            List<MemoryStore.ChatMessage> all = store.loadChat();
            if (all != null) {
                total = all.size();
            }
        } catch (Exception ignored) {
        }

        if (total == 0) {
            addEmptyCard("Nenhuma conversa guardada ainda. Volte ao início e vamos começar a nossa história.");
        } else {
            addEmptyCard("Você tem " + total
                    + (total == 1 ? " mensagem guardada" : " mensagens guardadas")
                    + " nas nossas conversas.");
        }
    }

    // ==================== MONTAGEM DOS CARTOES ====================

    private void addResultCard(MemoryStore.ChatMessage m, String term) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(15), dp(12), dp(15), dp(12));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(10);
        card.setLayoutParams(cardLp);

        // Linha de cima: quem falou e quando
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        boolean isUser = "user".equals(m.role);

        TextView author = new TextView(this);
        author.setText(isUser ? "Você" : "MiMo");
        author.setTextSize(13);
        author.setTypeface(null, Typeface.BOLD);
        author.setTextColor(ContextCompat.getColor(this,
                isUser ? R.color.ciano : R.color.texto_claro));
        author.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView when = new TextView(this);
        when.setText(formatDate(m.timestamp));
        when.setTextSize(11);
        when.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));

        row.addView(author);
        row.addView(when);

        // Texto da mensagem, com a palavra destacada
        TextView body = new TextView(this);
        body.setText(highlight(cleanText(m.text), term));
        body.setTextSize(14);
        body.setTextColor(ContextCompat.getColor(this, R.color.texto_claro));
        body.setLineSpacing(dp(2), 1f);

        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(6);
        body.setLayoutParams(bodyLp);

        card.addView(row);
        card.addView(body);
        listResults.addView(card);
    }

    private void addEmptyCard(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setGravity(Gravity.CENTER);
        tv.setLineSpacing(dp(3), 1f);
        tv.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));

        int p = dp(22);
        tv.setPadding(p, p, p, p);
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        listResults.addView(tv);
    }

    // ==================== APOIO ====================

    private String cleanText(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("**", "").replace("#", "").trim();
    }

    private CharSequence highlight(String text, String term) {
        if (text == null) {
            return "";
        }
        if (term == null || term.isEmpty()) {
            return text;
        }

        Locale ptBr = new Locale("pt", "BR");
        String lowerText = text.toLowerCase(ptBr);
        String lowerTerm = term.toLowerCase(ptBr);

        SpannableString span = new SpannableString(text);
        int color = ContextCompat.getColor(this, R.color.ciano);

        int start = 0;
        int guard = 0;
        while (guard < 200) {
            guard++;
            int idx = lowerText.indexOf(lowerTerm, start);
            if (idx < 0) {
                break;
            }
            int end = idx + lowerTerm.length();
            span.setSpan(new ForegroundColorSpan(color), idx, end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            span.setSpan(new StyleSpan(Typeface.BOLD), idx, end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            start = end;
        }
        return span;
    }

    private String formatDate(long timestamp) {
        if (timestamp <= 0) {
            return "";
        }
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("dd/MM • HH:mm", new Locale("pt", "BR"));
            return fmt.format(new Date(timestamp));
        } catch (Exception e) {
            return "";
        }
    }

    private int dp(int value) {
        float density = getResources().getDisplayMetrics().density;
        return (int) (value * density + 0.5f);
    }
}
