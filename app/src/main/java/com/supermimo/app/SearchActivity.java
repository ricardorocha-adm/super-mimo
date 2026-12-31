package com.supermimo.app;

import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * Busca global nas conversas do Super MiMo.
 * Filtra em tempo real, destaca a palavra encontrada
 * e mostra o contexto completo de cada resultado.
 */
public class SearchActivity extends AppCompatActivity {

    private MemoryStore store;
    private EditText edtSearch;
    private TextView btnClear;
    private TextView txtResultCount;
    private TextView txtEmpty;
    private RecyclerView listResults;
    private SearchAdapter adapter;
    private List<MemoryStore.ChatMessage> allMessages = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        store = new MemoryStore(this);
        allMessages = store.loadChat();

        edtSearch = findViewById(R.id.edtSearch);
        btnClear = findViewById(R.id.btnClear);
        txtResultCount = findViewById(R.id.txtResultCount);
        txtEmpty = findViewById(R.id.txtEmpty);
        listResults = findViewById(R.id.listResults);

        adapter = new SearchAdapter(index -> showContext(index));
        listResults.setLayoutManager(new LinearLayoutManager(this));
        listResults.setAdapter(adapter);

        // Busca em tempo real enquanto digita
        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                doSearch(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });

        btnClear.setOnClickListener(v -> edtSearch.setText(""));

        // Foco + teclado abrindo direto
        edtSearch.requestFocus();
        edtSearch.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(edtSearch, 0);
            }
        }, 300);

        doSearch("");
    }

    // ---------- Executa a busca ----------
    private void doSearch(String query) {
        String q = query.trim().toLowerCase();
        List<SearchAdapter.ResultItem> results = new ArrayList<>();

        if (!q.isEmpty()) {
            for (int i = 0; i < allMessages.size(); i++) {
                MemoryStore.ChatMessage m = allMessages.get(i);
                if (m.text != null && m.text.toLowerCase().contains(q)) {
                    SearchAdapter.ResultItem item = new SearchAdapter.ResultItem();
                    item.chatIndex = i;
                    item.message = m;
                    results.add(item);
                }
            }
        }

        adapter.setResults(results, query.trim());

        if (q.isEmpty()) {
            txtResultCount.setText("");
            txtEmpty.setText("🔍 Digite uma palavra para buscar em todas as nossas conversas!");
            txtEmpty.setVisibility(View.VISIBLE);
            listResults.setVisibility(View.GONE);
        } else if (results.isEmpty()) {
            txtResultCount.setText("Nenhum resultado para \"" + query.trim() + "\"");
            txtEmpty.setText("Nada encontrado 😅\nTente outra palavra ou parte dela!");
            txtEmpty.setVisibility(View.VISIBLE);
            listResults.setVisibility(View.GONE);
        } else {
            txtResultCount.setText(results.size() + (results.size() == 1 ? " resultado" : " resultados")
                    + " para \"" + query.trim() + "\"");
            txtEmpty.setVisibility(View.GONE);
            listResults.setVisibility(View.VISIBLE);
        }
    }

    // ---------- Mostra o contexto completo do resultado ----------
    private void showContext(int chatIndex) {
        String query = edtSearch.getText().toString().trim();
        SpannableStringBuilder sb = new SpannableStringBuilder();

        int start = Math.max(0, chatIndex - 1);
        int end = Math.min(allMessages.size() - 1, chatIndex + 1);

        for (int i = start; i <= end; i++) {
            MemoryStore.ChatMessage m = allMessages.get(i);
            boolean isUser = "user".equals(m.role);
            String label = isUser ? "Você 💙:\n" : "Mimo 🤖:\n";
            sb.append(label);
            sb.append(SearchAdapter.highlight(m.text, query));
            if (i < end) {
                sb.append("\n\n──────────\n\n");
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("💬 Contexto da conversa")
                .setMessage(sb)
                .setPositiveButton("Fechar", null)
                .show();
    }
}
