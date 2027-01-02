package com.supermimo.app;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Super MiMo — Tela de Busca.
 *
 * Procura nas conversas. Este arquivo nao depende de nenhuma classe
 * externa de adaptador: tudo o que ele precisa esta aqui dentro.
 */
public class SearchActivity extends AppCompatActivity {

    /** Um resultado encontrado na busca. */
    private static class Resultado {
        String espacoId;
        String espacoNome;
        String espacoIcone;
        String papel;
        String texto;
        String quando;
    }

    private EditText edtSearch;
    private TextView txtResultCount, txtEmpty;
    private RecyclerView listResults;
    private ImageView btnClear;

    private MemoryStore store;
    private SpaceStore spaceStore;

    private final List<Resultado> resultados = new ArrayList<>();
    private ResultadoAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        store = new MemoryStore(this);
        spaceStore = SpaceStore.get(this);

        edtSearch = findViewById(R.id.edtSearch);
        txtResultCount = findViewById(R.id.txtResultCount);
        txtEmpty = findViewById(R.id.txtEmpty);
        listResults = findViewById(R.id.listResults);
        btnClear = findViewById(R.id.btnClearSearch);

        View btnBack = findViewById(R.id.btnBackSearch);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        adapter = new ResultadoAdapter(this, resultados, this::abrirResultado);
        listResults.setLayoutManager(new LinearLayoutManager(this));
        listResults.setAdapter(adapter);

        if (btnClear != null) {
            btnClear.setOnClickListener(v -> edtSearch.setText(""));
        }

        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                buscar(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        edtSearch.requestFocus();
        mostrarVazio("Digite algo para buscar nas suas conversas");
    }

    // ==================== BUSCA ====================

    private void buscar(String termo) {
        resultados.clear();

        if (btnClear != null) {
            btnClear.setVisibility(termo.trim().isEmpty() ? View.GONE : View.VISIBLE);
        }

        String busca = normalizar(termo.trim());

        if (busca.isEmpty()) {
            adapter.notifyDataSetChanged();
            txtResultCount.setText("");
            mostrarVazio("Digite algo para buscar nas suas conversas");
            return;
        }

        String carimbo = new SimpleDateFormat("dd/MM/yyyy", new Locale("pt", "BR"))
                .format(new Date());

        try {
            Space espacoAtual = spaceStore.ativo();
            String espacoId = spaceStore.idAtivo();
            String espacoNome = espacoAtual != null ? espacoAtual.nome : "MiMo Hub";
            String espacoIcone = (espacoAtual != null && !espacoAtual.ehHub())
                    ? espacoAtual.icone : "📥";

            List<MemoryStore.ChatMessage> mensagens = store.loadChat();

            for (int i = 0; i < mensagens.size(); i++) {
                MemoryStore.ChatMessage m = mensagens.get(i);
                if (m == null || m.text == null) {
                    continue;
                }
                if (normalizar(m.text).contains(busca)) {
                    Resultado r = new Resultado();
                    r.espacoId = espacoId;
                    r.espacoNome = espacoNome;
                    r.espacoIcone = espacoIcone;
                    r.papel = m.role;
                    r.texto = m.text;
                    r.quando = carimbo;
                    resultados.add(r);
                }
            }
        } catch (Exception ignored) {
        }

        adapter.notifyDataSetChanged();

        if (resultados.isEmpty()) {
            txtResultCount.setText("");
            mostrarVazio("Nada encontrado para \"" + termo.trim() + "\"");
        } else {
            txtEmpty.setVisibility(View.GONE);
            listResults.setVisibility(View.VISIBLE);
            txtResultCount.setText(resultados.size() == 1
                    ? "1 resultado encontrado"
                    : resultados.size() + " resultados encontrados");
        }
    }

    /** Tira acentos e deixa minusculo, para a busca encontrar mais coisas. */
    private String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String t = java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFD);
        t = t.replaceAll("\\p{M}+", "");
        return t.toLowerCase(new Locale("pt", "BR"));
    }

    private void mostrarVazio(String mensagem) {
        if (txtEmpty != null) {
            txtEmpty.setText(mensagem);
            txtEmpty.setVisibility(View.VISIBLE);
        }
        if (listResults != null) {
            listResults.setVisibility(View.GONE);
        }
    }

    // ==================== ABRIR RESULTADO ====================

    private void abrirResultado(Resultado r) {
        if (r == null) {
            return;
        }
        try {
            if (r.espacoId != null && !r.espacoId.isEmpty()) {
                spaceStore.setAtivo(r.espacoId);
            }
        } catch (Exception ignored) {
        }

        Intent it = new Intent(this, ChatActivity.class);
        if (r.espacoId != null && !r.espacoId.isEmpty()) {
            it.putExtra(SpacesActivity.EXTRA_ABRIR_ESPACO, r.espacoId);
        }
        it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(it);
        finish();
    }

    // ==================== ADAPTADOR INTERNO ====================

    /** Interface de clique num resultado. */
    private interface OnResultadoClick {
        void onClick(Resultado r);
    }

    /** Adaptador da lista de resultados, escrito aqui dentro de proposito. */
    private static class ResultadoAdapter
            extends RecyclerView.Adapter<ResultadoAdapter.VH> {

        private final Context context;
        private final List<Resultado> itens;
        private final OnResultadoClick listener;

        ResultadoAdapter(Context context, List<Resultado> itens, OnResultadoClick listener) {
            this.context = context;
            this.itens = itens;
            this.listener = listener;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout raiz = new LinearLayout(context);
            raiz.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            raiz.setOrientation(LinearLayout.VERTICAL);
            int p = dp(12);
            raiz.setPadding(p, dp(10), p, dp(10));
            return new VH(raiz);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Resultado r = itens.get(position);

            h.txtOrigem.setText(r.espacoIcone + "  " + r.espacoNome);

            boolean doUsuario = "user".equals(r.papel);
            h.txtQuem.setText(doUsuario ? "Você" : "MiMo");

            String trecho = r.texto == null ? "" : r.texto.replace("\n", " ").trim();
            if (trecho.length() > 160) {
                trecho = trecho.substring(0, 160) + "...";
            }
            h.txtTexto.setText(trecho);
            h.txtQuando.setText(r.quando == null ? "" : r.quando);

            h.itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onClick(r);
                }
            });
        }

        @Override
        public int getItemCount() {
            return itens.size();
        }

        private int dp(int valor) {
            float d = context.getResources().getDisplayMetrics().density;
            return (int) (valor * d + 0.5f);
        }

        class VH extends RecyclerView.ViewHolder {

            TextView txtOrigem, txtQuem, txtTexto, txtQuando;

            VH(@NonNull View itemView) {
                super(itemView);
                LinearLayout raiz = (LinearLayout) itemView;

                txtOrigem = new TextView(context);
                txtOrigem.setTextSize(12);
                txtOrigem.setTextColor(cor("#00C2FF"));
                raiz.addView(txtOrigem);

                LinearLayout linha = new LinearLayout(context);
                linha.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams lpLinha = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lpLinha.topMargin = dp(4);
                linha.setLayoutParams(lpLinha);

                txtQuem = new TextView(context);
                txtQuem.setTextSize(12);
                txtQuem.setTextColor(cor("#8FA3B8"));
                linha.addView(txtQuem);

                txtQuando = new TextView(context);
                txtQuando.setTextSize(12);
                txtQuando.setTextColor(cor("#8FA3B8"));
                LinearLayout.LayoutParams lpQuando = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lpQuando.leftMargin = dp(10);
                txtQuando.setLayoutParams(lpQuando);
                linha.addView(txtQuando);

                raiz.addView(linha);

                txtTexto = new TextView(context);
                txtTexto.setTextSize(15);
                txtTexto.setTextColor(cor("#F2F7FB"));
                txtTexto.setMaxLines(4);
                txtTexto.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams lpTexto = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lpTexto.topMargin = dp(4);
                txtTexto.setLayoutParams(lpTexto);
                raiz.addView(txtTexto);

                // Separador discreto entre os resultados
                View sep = new View(context);
                LinearLayout.LayoutParams lpSep = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                lpSep.topMargin = dp(10);
                sep.setLayoutParams(lpSep);
                sep.setBackgroundColor(cor("#152B40"));
                raiz.addView(sep);
            }

            private int cor(String hex) {
                return android.graphics.Color.parseColor(hex);
            }
        }
    }
}
