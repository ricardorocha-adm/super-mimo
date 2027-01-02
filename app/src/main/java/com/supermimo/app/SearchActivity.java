package com.supermimo.app;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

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
 * Procura em todas as conversas de todos os espacos.
 * Os identificadores deste arquivo combinam exatamente com o
 * activity_search.xml, para nunca mais dessincronizar.
 */
public class SearchActivity extends AppCompatActivity {

    /** Um resultado encontrado na busca. */
    public static class Resultado {
        public String espacoId;
        public String espacoNome;
        public String espacoIcone;
        public String papel;
        public String texto;
        public int indice;
        public String quando;

        public Resultado(String espacoId, String espacoNome, String espacoIcone,
                         String papel, String texto, int indice, String quando) {
            this.espacoId = espacoId;
            this.espacoNome = espacoNome;
            this.espacoIcone = espacoIcone;
            this.papel = papel;
            this.texto = texto;
            this.indice = indice;
            this.quando = quando;
        }
    }

    private EditText edtSearch;
    private TextView txtResultCount, txtEmpty;
    private RecyclerView listResults;
    private ImageView btnClear;

    private SpaceStore spaceStore;
    private SearchResultAdapter adapter;
    private final List<Resultado> resultados = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        spaceStore = SpaceStore.get(this);

        edtSearch = findViewById(R.id.edtSearch);
        txtResultCount = findViewById(R.id.txtResultCount);
        txtEmpty = findViewById(R.id.txtEmpty);
        listResults = findViewById(R.id.listResults);
        btnClear = findViewById(R.id.btnClearSearch);

        ImageView btnBack = findViewById(R.id.btnBackSearch);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        adapter = new SearchResultAdapter(resultados, this::abrirResultado);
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
            List<Space> espacos = spaceStore.listar();
            String ativoId = spaceStore.idAtivo();

            for (Space espaco : espacos) {
                MemoryStore loja = new MemoryStore(this, espaco.id);
                List<MemoryStore.ChatMessage> mensagens = loja.loadChat();

                for (int i = 0; i < mensagens.size(); i++) {
                    MemoryStore.ChatMessage m = mensagens.get(i);
                    if (m == null || m.text == null) {
                        continue;
                    }
                    if (normalizar(m.text).contains(busca)) {
                        resultados.add(new Resultado(
                                espaco.id,
                                espaco.nome,
                                espaco.ehHub() ? "📥" : espaco.icone,
                                m.role,
                                m.text,
                                i,
                                carimbo));
                    }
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
            spaceStore.setAtivo(r.espacoId);
        } catch (Exception ignored) {
        }

        Intent it = new Intent(this, ChatActivity.class);
        it.putExtra(SpacesActivity.EXTRA_ABRIR_ESPACO, r.espacoId);
        it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(it);
        finish();
    }
}
